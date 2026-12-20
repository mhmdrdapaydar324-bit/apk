# Cardinal Messenger Android — 60fps Tab/Keyboard Smoothness, Telegram `@` Mentions & Replies, Emoji Pack, Compact Graphical Pencil Sheet & Official Logo (v3.4.5)

> **Instructions for the AI Coding Assistant:**
> The **backend server (`https://best-zone.ir/messenger/api/v1/`) has been updated to v3.4.3** with:
> - Real-time **Telegram-style Unread Replies & `@Mentions`** (`unread_mentions_count`, `unread_mention_message_ids` on every group chat in `GET /chats`, `unread_mentions_by_chat` in `GET /sync`, and `POST /api/v1/chats/{id}/mentions/read`).
> - Full **Group/Channel/Message context** inside Admin `@support` warnings.
> - Official **Cardinal Origami Logo** (`cardinal_icon_fg_1797603676319.jpg`, navy `#0D1931` background).
>
> **DO NOT rewrite working v3.4.4 features** (Preview Mode, Channel/Group member privacy, Room cache, ads, badges). Apply **ONLY** the 7 targeted upgrades below.

---

## Fix 1 — Eliminate Tab-Switching Lag on Home Screen (`همه / خصوصی / گروه‌ها / کانال‌ها / خوانده‌نشده`)
**Observed in video (`f_123`):** Swiping or tapping across folder tabs in `HorizontalPager` drops frames and stutters.

**Exact root-cause fixes in Compose:**
1. **Never filter or sort `chats` inside a Composable body:**
   - Pre-compute `chatsByTab: StateFlow<Map<String, List<ChatUiModel>>>` inside `ChatListViewModel` on **`Dispatchers.Default`** whenever the underlying Room `chats` flow emits.
   - Mark `ChatUiModel` with **`@Immutable`** (using only primitive/immutable fields — no raw mutable `List`/`Map`!) so Compose skips unchanged rows 100%.
2. **Optimize `HorizontalPager` + `LazyColumn`:**
   - Set `HorizontalPager(beyondViewportPageCount = 0, ...)` so off-screen folder tabs don't compose/measure 5 `LazyColumn`s at once!
   - When the user **taps** a tab pill (`همه` → `کانال‌ها`), jump directly with `pagerState.scrollToPage(targetIndex)` (instant 0ms switch without dragging 3 intermediate pages across the GPU!); keep natural swipe for finger gestures.
   - Give every `LazyColumn` stable `key = { it.id }` and `contentType = { it.type }`.
3. **Eliminate row overdraw & image re-decoding:**
   - Remove expensive per-row `shadow()`, `blur()`, or nested `Surface` elevations on chat list rows; use a flat background + crisp `0.5.dp` divider.
   - On Coil `ImageRequest` for chat avatars, explicitly set `.size(96, 96)`, `.memoryCacheKey(avatarUrl)`, and `.crossfade(false)` on list rows so cached avatars paint in 1 frame with zero decode stutter!

---

## Fix 2 — Eliminate Keyboard Open & Close Lag (`ChatScreen` IME Smoothness)
**Observed bug:** Opening and closing the soft keyboard in `ChatScreen` causes visible jank/stutter.

**Exact root-cause fixes:**
1. **Fix double-resize conflict:**
   - Ensure `WindowCompat.setDecorFitsSystemWindows(window, false)` is enabled (`enableEdgeToEdge()`) AND **`Modifier.imePadding()` is applied ONLY ONCE** on the `ChatScreen` bottom container / `Scaffold` root — NEVER simultaneously on both `MainActivity`'s root `NavHost` AND inside `ChatScreen`!
   - In `AndroidManifest.xml`, keep `android:windowSoftInputMode="adjustResize"` (required for WindowInsets IME animation on API 30+), and use **`Modifier.imeNestedScroll()`** on the message `LazyColumn` for native synchronized keyboard movement.
2. **Decouple `MessageList` from `draftText` & `ime` recompositions:**
   - Extract the messages `LazyColumn` into a dedicated **`MessageListSection(...)`** Composable whose parameters are ONLY `@Immutable` message list + stable `remember`ed callbacks — **NEVER pass `draftText`, `isEmojiOpen`, or `imeHeight` into `MessageListSection`!**
   - That way, typing or sliding the keyboard triggers **0 recompositions** of chat bubbles!
   - Do **NOT** trigger `listState.animateScrollToItem(...)` repeatedly during every IME inset frame; with `reverseLayout = true`, the newest messages naturally stay pinned smoothly above the composer with zero scroll fighting!
3. **Zero-jump swap between System Keyboard & Emoji Pack Panel:**
   - Track `lastKnownKeyboardHeightDp` (captured whenever `WindowInsets.ime.getBottom(density) > 100.dp`, default `290.dp`).
   - When switching from Keyboard → Emoji Panel, hold that exact height (`Modifier.height(lastKnownKeyboardHeightDp)`) and hide the IME cleanly (`focusManager` / `softwareKeyboardController?.hide()`) so the composer bar does NOT bounce up and down!

---

## Fix 3 — Declutter the Chat Composer Bar + Add Built-In Categorized Emoji Pack Panel
**Observed in video (`f_073`):** The bottom composer bar is cluttered (`A` Formatting + `پیام...` + `🔔` Silent + `📎` Attach + `➤` Send) and has NO Emoji Pack button!

**Exact Telegram-style redesign:**
1. **Clean 4-element Composer Bar (RTL order: Right → Left):**
   - **Start (Right):** **`😊` Emoji / `⌨️` Keyboard Toggle IconButton** (`40.dp`) — toggles the built-in Emoji Pack Panel smoothly.
   - **Center:** Clean, airy rounded input pill (`پیام...`, `1..5` lines, NO icons crammed inside the text box!).
   - **End-Inner:** **`📎` Attachment IconButton** (`40.dp`) — opens a compact graphical **Attachment Bottom Sheet** containing:
     - `ارسال لینک تصویر / ویدیو / فایل`
     - `ساخت نظرسنجی`
     - `ارسال زمان‌بندی‌شده ⏰`
     - `ارسال بی‌صدا 🔕` (Switch toggle — when enabled, show only a tiny subtle `🔕` pill above the composer so the bar stays uncluttered!)
     - `قالب‌بندی متن (Bold / Italic / Code)` (toggles a slim inline format bar only when requested!)
   - **End-Outer:** Circular accent **`➤` Send Button** (`44.dp`) — **Tap** sends immediately; **Long-Press** opens a sleek Telegram popup (`ارسال بی‌صدا 🔕` / `ارسال زمان‌بندی‌شده ⏰`)!
2. **Built-In Categorized Emoji Pack Panel (`CardinalEmojiPanel`):**
   - Displayed directly under the composer bar at `lastKnownKeyboardHeightDp` (`~290.dp`), opaque surface matching active Dark/Light theme.
   - **Top compact 8-tab category strip:**
     1. `🕒` اخیر (persisted in SharedPreferences/DataStore — last 24 used emojis)
     2. `😀` صورتک‌ها (80+ smileys & expressions)
     3. `👋` دست‌ها و افراد (50+ gestures & people)
     4. `❤️` قلب و احساسات (45+ hearts, stars, sparkles, fire, crowns)
     5. `🐱` حیوانات و طبیعت (45+ animals, plants, weather)
     6. `🍕` خوراکی و نوشیدنی (40+ foods & drinks)
     7. `⚽` فعالیت و اشیا (45+ sports, games, tech, music)
     8. `🇮🇷` پرچم‌ها و نمادها (30+ flags including 🇮🇷 & checkmarks)
   - **Fast Grid:** `LazyVerticalGrid(columns = GridCells.Fixed(8))` with `26.sp` crisp emoji cells and zero stutter.
   - **Cursor-aware insertion:** Use `TextFieldValue` so tapping an emoji inserts at `selection.start` (not always at the end!), and include a **`⌫` Backspace button** on the category bar that deletes cleanly at cursor (handling surrogate pairs / multi-codepoint emojis properly via `BreakIterator.getCharacterInstance()`!).
   - Tapping the `TextField` closes the Emoji Panel and brings back the system keyboard seamlessly; pressing Android system Back closes the Emoji Panel first before leaving `ChatScreen`.

---

## Fix 4 — Telegram-Style Unread Replies & `@Mentions` Badge + Floating `@` Jump FAB (Synced with Backend v3.4.3!)
**User requirement:** When someone replies to your message in a group OR tags your `@username`, you must immediately see it and jump straight to it just like Telegram!

**Backend v3.4.3 contract (already live!):**
- `GET /chats`: every group chat includes:
  - `@SerializedName("unread_mentions_count") val unreadMentionsCount: Int = 0`
  - `@SerializedName("unread_mention_message_ids") val unreadMentionMessageIds: List<Long> = emptyList()`
- `GET /sync`: response includes:
  - `@SerializedName("unread_mentions_by_chat") val unreadMentionsByChat: Map<String, UnreadMentionInfoDto> = emptyMap()`
  where `UnreadMentionInfoDto(val count: Int, @SerializedName("message_ids") val messageIds: List<Long>)`.
- `POST /chats/{id}/mentions/read` with JSON body `{ "message_id": Long }` → returns updated `unread_mentions_count` & `unread_mention_message_ids`.

**Android UI & Behavior:**
1. **Persist & Sync:** Add `unreadMentionsCount: Int = 0` and `unreadMentionIdsJson: String = "[]"` to `ChatEntity` (or in-memory + Room) and update them on every `GET /chats` and `GET /sync`.
2. **Group Row on Home Chat List:**
   - Whenever `chat.type == "group" && chat.unreadMentionsCount > 0`, render a crisp **`22.dp` circular accent `@` badge** (`#3390EC` / primary gradient, bold white `@`) right next to the unread count pill!
3. **Floating `@` Jump Button inside Group `ChatScreen`:**
   - Whenever `unreadMentionsCount > 0`, float a sleek **`44.dp` circular `@` FAB** (with small unread mention count pill on top) right above the Scroll-to-Bottom FAB (shifts smoothly when Scroll-to-Bottom FAB is visible).
   - **Tapping `@` FAB:**
     1. Pops the oldest unread `message_id` from `unreadMentionMessageIds`.
     2. Scrolls smoothly to that message (auto-loading older pages via `before_id` if not yet loaded) and triggers a `1.4s` soft accent glow/pulse highlight on the target bubble!
     3. Calls `POST /chats/{id}/mentions/read` with `{ "message_id": targetId }` and decrements the badge immediately (optimistic update!).
   - **Auto-clear when visible:** If a user is already at the bottom viewing an incoming reply/mention in the viewport, automatically call `POST /chats/{id}/mentions/read` for the newest visible mention ID so no ghost `@` badge remains!
   - **Visual highlight in message text:** Highlight `@my_username` mentions inside group bubbles with a subtle accent background pill so tags stand out at a glance.

---

## Fix 5 — Redesign Pencil FAB Sheet into a Compact, Graphical 2×2 Bento Grid (`f_112`)
**Observed in video (`f_112`):** Clicking the purple Pencil FAB currently opens a tall vertical list (`شروع گفت‌وگو یا ساخت فضا`) taking half the screen.

**Exact redesign (matching Web v3.4.3!):**
- Keep total sheet height compact (`~270.dp`–`300.dp`) with sleek rounded corners (`24.dp` top radius) and a crisp drag handle + short header **`شروع سریع کاردینال`**:
- **2×2 Colorful Graphical Bento Grid** (`Arrangement.spacedBy(10.dp)`):
  1. **چت خصوصی** — Sky-Blue gradient rounded icon box (`#0EA5E9 → #2563EB`) + Chat icon + subtitle `موبایل یا @آیدی`
  2. **گروه جدید** — Violet gradient rounded icon box (`#8B5CF6 → #6366F1`) + Group icon + subtitle `تا ۲۰۰ عضو`
  3. **کانال جدید** — Amber-Rose gradient rounded icon box (`#F59E0B → #EF4444`) + Megaphone icon + subtitle `انتشار و آمار`
  4. **عضویت با لینک** — Emerald gradient rounded icon box (`#10B981 → #0D9488`) + Link icon + subtitle `کد یا لینک دعوت`
  *(Each tile is a sleek rounded `16.dp` tinted card, `~82.dp` tall, subtle `1.dp` border, crisp ripple!)*
- **Compact Bottom Quick Strip** (2 equal side-by-side pill buttons, `44.dp` height):
  - **🔖 پیام‌های ذخیره‌شده** (with Official Blue Checkmark!)
  - **🧭 کاوش کانال‌ها**

---

## Fix 6 — Integrate Official Cardinal Origami Logo (`cardinal_icon_fg_1797603676319.jpg`)
Integrate the official geometric red Origami Cardinal logo (on deep navy `#0D1931`) cleanly across the app:
1. **Adaptive App Launcher Icon (`res/mipmap-anydpi-v26/ic_launcher.xml` & `ic_launcher_round.xml`):**
   - `background`: solid color **`#0D1931`** (exact corner match of the logo so there are ZERO seams on any launcher mask!).
   - `foreground`: `cardinal_icon_fg_1797603676319.jpg` inset safely inside the `66%` adaptive safe-zone so the origami wings & tail are never clipped!
2. **Splash Screen (`Theme.SplashScreen`):** Background `#0D1931`, centered Cardinal logo icon.
3. **Auth Screen (Login/Register) & Home TopAppBar / Navigation Drawer:**
   - Replace placeholder icons on Login/Register with a crisp `76.dp` rounded-`20.dp` Cardinal logo with subtle crimson glow shadow.
   - Show a sleek `28.dp` rounded Cardinal logo beside «کاردینال» in the Home TopAppBar and Drawer footer.

---

## Fix 7 (Bonus Bug Caught in Video `f_144` & `f_171`) — Preserve Group Members When Returning From a Member's Profile
**Observed in video (`f_144` & `f_171`):** From `اطلاعات گروه → اعضا`, tapping a member (`امیر محمد` or `پوریا`) to open their profile and pressing Back caused the Group Info screen to suddenly show **`فهرست اعضا در دسترس نیست.`** even for the group owner!

**Exact fix:**
- Scope `ChatInfoViewModel` strictly **per `NavBackStackEntry`** (never share a single Activity-scoped `ChatInfoViewModel` across stacked `ChatInfoScreen` destinations!) AND key cached member lists by `chatId` (`membersByChatId: Map<Long, List<ChatMember>>`).
- On `Lifecycle.Event.ON_RESUME`, if `canViewMembers || canViewAdmins` is true and `members` is empty for the current `chatId`, immediately re-fetch `GET /chats/{id}`.

---

## Verification Checklist
- [ ] Switching tabs (`همه`, `خصوصی`, `گروه‌ها`, `کانال‌ها`, `خوانده‌نشده`) is instant and 60fps with zero stutter.
- [ ] Opening & closing the soft keyboard in `ChatScreen` is silky smooth with zero double-resize bounce.
- [ ] Composer bar is clean (`😊` | `پیام...` | `📎` | `➤`); secondary tools (`ارسال بی‌صدا`, `زمان‌بندی`, `نظرسنجی`, `قالب‌بندی`) live cleanly in `📎` sheet and Send long-press.
- [ ] Tapping `😊` opens the 8-category Emoji Pack Panel at the exact keyboard height with cursor-aware insert, recent emojis, and `⌫` delete.
- [ ] Getting a reply or `@username` tag in a group shows the circular **`@`** badge on the chat list AND the floating **`@`** jump button inside the group; tapping `@` jumps directly to the message, highlights it, and marks it read via `POST /chats/{id}/mentions/read`.
- [ ] Tapping the Pencil FAB opens the compact, graphical 2×2 Bento grid + quick strip (half the old height!).
- [ ] Official Cardinal Origami Logo appears cleanly on Launcher Icon, Splash, Login, and TopAppBar.
- [ ] Opening a member's profile from Group Info and pressing Back preserves the Group's full `اعضا` list (`فهرست اعضا در دسترس نیست` never appears falsely).
