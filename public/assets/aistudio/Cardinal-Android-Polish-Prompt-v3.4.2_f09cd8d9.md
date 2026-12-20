# Cardinal Messenger Android — Targeted Bugfix & UI/UX Polish Prompt (v3.4.2)

> **Instructions for the AI Coding Assistant:**
> The Cardinal Messenger Android app (v3.4.1) is already built, connected to `https://best-zone.ir/messenger/api/v1/`, and working very well. **DO NOT rewrite or break existing working screens, Room entities, Retrofit API clients, sync polling, themes, or v3.4.1 features.**
> Apply **ONLY** the 9 targeted, surgical bugfixes and UI/UX polish improvements listed below, identified from live QA testing on a physical device. Keep Kotlin + Jetpack Compose + Material 3 + Persian RTL (Vazirmatn) idioms clean and production-grade.

---

## Fix 1 — Auto-Scroll to Bottom on Send, Keyboard Open, & New Incoming Messages (Critical UX Bug)
**Observed bug:** When sending a message in a chat/group, the `LazyColumn` does not automatically scroll down to reveal the newly sent message (and opening the soft keyboard can cover the latest messages).

**Exact behavior to implement in `ChatScreen`:**
1. Track whether the user is currently near the bottom of the message list (`isNearBottom: State<Boolean>`):
   - If `reverseLayout = true`: near bottom means `firstVisibleItemIndex <= 2`.
   - If `reverseLayout = false`: near bottom means `lastVisibleItemIndex >= totalItems - 3`.
2. **Always auto-scroll to the newest message immediately** when:
   - The current user sends a message (both on optimistic local insert AND after server confirmation). Use `listState.animateScrollToItem(targetIndex)` (or `scrollToItem` if > 15 items away, then smooth scroll).
   - The chat first finishes loading its initial page of messages.
   - The soft keyboard opens (`WindowInsets.ime` grows) **while** `isNearBottom` is true — keep the latest message pinned cleanly right above the composer bar!
3. **When a new incoming message arrives via sync/poll:**
   - If `isNearBottom` is `true`, automatically animate-scroll to the newest message.
   - If `isNearBottom` is `false` (user is reading older history above), **DO NOT force-scroll**; instead increment a `pendingNewCount` counter and show a sleek floating circular **`↓` Scroll-to-Bottom FAB** anchored bottom-start (left in RTL, above the composer) with a small accent badge when `pendingNewCount > 0`. Tapping the FAB smoothly scrolls to the newest message and resets `pendingNewCount = 0`.
4. Ensure `before_id` scroll-up pagination anchor preservation remains 100% intact (prepending older history must NEVER trigger auto-scroll to bottom!).

---

## Fix 2 — Glass Link Buttons `[Label](https://url)` Rendering & Clean URL Autolinking (Critical Visual Bug)
**Observed bugs:**
1. In the chat stream, a message containing `[دکمه شیشه‌ای](https://example.com)` currently renders **BOTH** the raw Markdown text `[دکمه شیشه‌ای](https://example.com)` (with `(https://example.com)` underlined including the leading `(`!) **AND** the glass button below it.
2. In the main Chat List last-message preview (and Reply Quote previews), it displays raw Markdown `ممد جقی: [دکمه شیشه‌ای](https://example.com)` instead of clean text.

**Exact fix:**
1. Create a shared `GlassButtonParser` helper:
   - Regex: `Regex("""\[([^\]\n]{1,80})\]\((https?://[^\s\)\n]+)\)""")`
   - Extract all `(label, url)` pairs as a list of `GlassButton(label, url)` (validate `url` starts with `http://` or `https://`).
   - **Strip all matched `[label](url)` tokens from the message body text**, collapse any redundant blank lines left behind, and `.trim()`.
   - In `MessageBubble`:
     - Only render the text composable if the **cleaned body text is non-empty**. (So a message that is purely `[دکمه شیشه‌ای](https://example.com)` renders **ONLY** the clean glass button — zero raw markdown brackets or raw URL above it!)
     - Render extracted glass buttons below the body text as sleek translucent Material 3 pill/card buttons (`RoundedCornerShape(12.dp)`, subtle glass surface + hairline border, `label` + external-link icon `↗`) that open the URL safely in Custom Tabs / external browser.
2. In **Chat List preview** (`last_message` snippet) and **Reply Quote preview**:
   - Replace every `[label](https://url)` match with `"🔗 $label"` so the chat list shows `ممد جقی: 🔗 دکمه شیشه‌ای` instead of raw Markdown!
3. Fix the **plain URL autolinker** (for normal `https://...` links in messages):
   - Match `Regex("""https?://[^\s<]+""", RegexOption.IGNORE_CASE)`.
   - NEVER include a leading `(` or `[` in the matched span.
   - Strip trailing sentence punctuation (`.,،؛!?:;'"»\]}`) AND strip trailing `)` **only when unmatched** (`count('(') < count(')')`), matching Cardinal Web's balanced-parenthesis rule so Wikipedia URLs like `https://en.wikipedia.org/wiki/Foo_(bar)` keep their closing `)` while `(https://example.com)` links ONLY `https://example.com` without underlining either parenthesis!

---

## Fix 3 — Clean Outgoing Bubble Footer & Group Sender Avatars (Visual Polish)
**Observed bug:** Inside group chats, every outgoing blue bubble currently displays the user's **Yellow VIP + Blue Official verification badges inside the bottom timestamp footer** right next to the read-receipt `[✓✓]` micro-pill (`[✓✓] ۱۱:۵۳ [yellow] [blue]`). This clutters short bubbles and visually competes with the read-receipt checkmarks.

**Exact fix:**
1. **Remove user verification badges (`is_verified_blue` / `is_premium_yellow`) from the message bubble's bottom metadata/timestamp footer.**
   - The bottom metadata row should contain ONLY: `[expiry ⏳]` `[star ★]` `[silent 🔕]` `[views (channels)]` `[edited]` `[HH:mm]` `[✓ / ✓✓ Micro-Pill]`.
   - Verification badges belong next to the **sender's name header** on incoming group messages (first bubble of a sender run), in chat headers, chat list rows, profiles, and member lists — NEVER duplicated in every outgoing bubble's timestamp footer.
2. **Outgoing Group Message Sender Avatar (matching Cardinal Web v3.4.0):**
   - In group chats (`chat.type == "group"`), show the current user's compact `30.dp` `CardinalAvatar` (with Gold/Blue/Dual VIP ring) on the outer trailing edge (Right side in RTL) of the **last bubble** in each consecutive outgoing run (with a `30.dp` spacer on non-last messages in the run for crisp vertical alignment), mirroring incoming senders' avatars on the left.
3. **VIP/Official Group Bubble Border Polish:**
   - In group chats, when a sender has **both** Official Blue + VIP Gold badges, stroke the bubble border (`1.25.dp`) with a refined **Blue → Gold horizontal/diagonal gradient** (`#2AABEE` → `#F59E0B`) instead of a flat single gold stroke so it harmonizes with the dual avatar ring.
   - Ensure consistent vertical bubble spacing: `3.dp` between consecutive messages from the same sender, `10.dp` between different senders.

---

## Fix 4 — Unified `CardinalAvatar`: Fix Blank Initials Fallback & Official Blue Ring Everywhere (Bug + Visual Polish)
**Observed bugs:**
1. In **Group Info → Members** (`اطلاعات گروه → اعضا`), some members (e.g., `پوریا`) render as a **completely blank solid colored circle with no initials** when their `avatar_url` fails to load or is still loading.
2. In the **Chat List**, `پشتیبانی رسمی کاردینال` (`@support`) and `پیام‌های ذخیره‌شده` (`type == "saved"`) are missing the **Official Blue outer ring** around their avatar, and `@support` shows plain initials `پر` instead of a clean shield/support badge avatar.

**Exact fix in the shared `CardinalAvatar` composable (used across Chat List, Chat Header, Group Messages, Drawer, Profile, Contacts, and Group Members):**
1. **Bulletproof initials fallback (NEVER a blank circle!):**
   - Always render the colored circle + crisp centered white initials underneath (or use Coil's `SubcomposeAsyncImage` with `loading` and `error` both showing the initials composable!).
   - Initials logic for Persian & Latin names:
     - Split trimmed `fullName` by whitespace.
     - 1 word (e.g. `"پوریا"` or `"بازیکن"`): take the first **1** grapheme/character (`"پ"`, `"ب"`) — clean, bold, centered!
     - 2+ words (e.g. `"امیر محمد"`): take first letter of first word + first letter of second word (`"ا م"` or `"ام"` with proper spacing so Persian letters don't awkwardly ligature unless intended; actually `"ا‌م"` with ZWNJ `\u200C` or single-space `"ا م"` looks super clean in Vazirmatn!).
     - Fallback if blank: `"؟"`.
2. **Official Blue / VIP Gold / Dual Ring logic applies uniformly to ALL avatar types (photo, initials, icon, Saved Messages, `@support`):**
   - Compute:
     - `hasBlue = isSaved || isSupportBot || entity.isVerifiedBlue`
     - `hasYellow = !isSaved && !isSupportBot && isYellowBadgeActive(entity)`
   - Ring stroke (`2.dp`–`2.5.dp` with a crisp `1.5.dp` dark/surface inner gap between ring and avatar circle):
     - `hasBlue && hasYellow` → Dual gradient ring (`#2AABEE` → `#38BDF8` → `#F59E0B` → `#FDE047`).
     - `hasYellow` → Gold gradient ring (`#F59E0B` → `#FDE047`).
     - `hasBlue` → Official Blue gradient ring (`#2AABEE` → `#38BDF8`) — this ensures **`@support`**, **`پیام‌های ذخیره‌شده`**, and every blue-verified user/group/channel ALWAYS display the signature Official Blue ring!
3. **`@support` Bot Special Avatar Icon:**
   - When `isSupportBot == true` and `avatar_url` is null/failed, render a sleek verified **Shield / Support Headset vector icon** (`Icons.Rounded.VerifiedUser` or `Icons.Rounded.SupportAgent`, white, ~52% of avatar size) on a `#1D9BF0` → `#0284C7` gradient circle inside the Official Blue ring — instead of plain text initials `پر`.

---

## Fix 5 — Group Info Member Rows: Replace 4 Cramped Inline Admin Icons with a Safe `⋮` Action BottomSheet (Critical UX & Safety Bug)
**Observed bug:** In **Group Info → Members (`اعضا`)**, each member row has 4 raw icon buttons inline (`⊘` Ban, `👤-` Kick, `⇄` Transfer Ownership, `🛡️+` Promote). This takes ~160dp of horizontal space, **crushing usernames down to `@p...` / `@s...`**, AND makes destructive actions (Ban, Kick, Transfer Ownership) dangerously easy to tap accidentally while scrolling!

**Exact fix in `ChatInfoScreen` member list:**
1. Remove the 4 inline action icon buttons from every member row.
2. Each member row should show cleanly with generous horizontal room:
   - `CardinalAvatar` (`44.dp`, with VIP/Blue/Dual ring + online dot)
   - Full name + Official Blue / VIP Gold badges + Emoji Status (if any) + Role pill (`مالک` in gold, `مدیر` in blue/violet, or custom title)
   - Full `@username` (and last seen / online subtitle) — **never truncated to 1 character!**
   - Only when the current user has moderation permissions over this member: a single clean **`⋮` (`Icons.Rounded.MoreVert`) `IconButton`** on the trailing edge (left in RTL).
3. Tapping `⋮` (or long-pressing a member row) opens a clean Material 3 **`ModalBottomSheet`** titled with the member's name, avatar, and `@username`, containing clear labeled rows with icons:
   - `مشاهده پروفایل / ارسال پیام`
   - `ارتقا به مدیر / ویرایش دسترسی‌ها` (for owner or admins with `can_promote_admins`) → opens the granular admin permissions sheet
   - `عزل از مدیریت` (if member is currently admin)
   - `انتقال مالکیت گروه` (owner only, amber warning color) → **requires explicit AlertDialog confirmation** (`آیا از انتقال کامل مالکیت به «...» مطمئن هستید؟`)
   - `حذف از گروه` (red-tinted) → requires confirmation dialog
   - `مسدودسازی در گروه` (red) → requires confirmation dialog with optional reason
4. Tapping the member row directly opens their User Profile / starts a Private Chat.

---

## Fix 6 — Hide Delivery Ticks on Saved Messages & Channels in Chat List (Parity Polish)
**Observed bug:** In the Chat List, `پیام‌های ذخیره‌شده` (`type == "saved"`) currently shows a single grey tick `✓` next to the timestamp (`دیروز`).

**Exact fix:**
- In `ChatListItem` and `MessageBubble`, **do NOT show delivery/read ticks (`✓` / `✓✓`)** when `chat.type == "saved"` or `chat.type == "channel"` (matching Telegram and Cardinal Web).
- Keep `✓` (sent), `✓✓` grey (delivered), and `✓✓` bright blue (read) strictly for outgoing messages in `private` and `group` chats.

---

## Fix 7 — Active Sessions Date/Time Formatting (Bug Fix)
**Observed bug:** In `Profile & Settings → نشست‌های فعال`, all sessions display only `۱۱:۵۳` (time without date, or current clock time instead of actual `last_used_at` / `created_at` date).

**Exact fix:**
- Parse each session's `last_used_at` (fallback `created_at`) ISO/SQL timestamp accurately using the server's timezone (`Asia/Tehran` / UTC offset returned by API) and format it in Persian relative format:
  - Same day: `"امروز، ۱۱:۵۳"`
  - Yesterday: `"دیروز، ۲۲:۱۰"`
  - Older: Jalali (Persian) date + time, e.g. `"۲۵ آذر، ۱۴:۲۰"` (or formatted short date + `HH:mm`).
- Display `IP • زمان آخرین فعالیت` cleanly with `dir = Ltr` on the IP address so BiDi never scrambles numbers.

---

## Fix 8 — Persian Copy, Font Slider & Emoji Status Polish
1. **Notification toggle subtitle** in `SettingsScreen`:
   - Change `"برای گفت‌وگوهای غیربی‌صدا خارج و داخل برنامه اعلان می‌آید"` → `"برای گفت‌وگوهای باصدا، داخل و خارج از برنامه اعلان ارسال می‌شود"` (fixes missing space in `غیربی‌صدا`).
2. **Font size slider label** in `SettingsScreen`:
   - Replace mixed `"۱۴px"` with clean Persian `"۱۴ پیکسل"` (or pure LTR `"14px"`), and refine the Material 3 `Slider` track height (`6.dp`) and thumb size (`18.dp` circle) so it doesn't look overly bulky.
3. **Emoji Status visibility check**:
   - Confirm that when a VIP/Official user selects an Emoji Status (e.g. `👑`), it renders immediately right after their verification badges in: Navigation Drawer header, Profile header, Chat List (private chats), Chat Header, Group message sender names, and Member lists.

---

## Fix 9 — Quick Regression Checklist Before Finishing
Verify all of the following still work seamlessly after applying Fixes 1–8:
- [ ] Sending a text/media/reply message in private chat, group, channel, and Saved Messages **auto-scrolls smoothly to the newest message**, even when the keyboard is open.
- [ ] Scrolling up loads older messages via `before_id` **without jumping**, and shows the `↓` FAB when away from bottom.
- [ ] A message `[دکمه شیشه‌ای](https://example.com)` renders **only** the glass button (no raw markdown text, no underlined parenthesis) and previews in Chat List as `🔗 دکمه شیشه‌ای`.
- [ ] Plain links in parentheses `(https://example.com)` underline ONLY `https://example.com`, while balanced-paren URLs like `https://en.wikipedia.org/wiki/Iran_(country)` stay 100% clickable.
- [ ] Outgoing group bubbles have clean timestamp footers (no duplicate VIP/Blue badges next to `✓✓`) and display the sender's avatar on the right edge of the last message in a run.
- [ ] No member avatar in Group Info ever appears as a blank circle (always shows crisp initials when `avatar_url` is null/loading/broken).
- [ ] Group Info member rows show full `@username` cleanly and manage members via the safe `⋮` BottomSheet with confirmation dialogs for Kick/Ban/Transfer Ownership.
- [ ] `@support` (with shield icon) and `پیام‌های ذخیره‌شده` both display the **Official Blue outer ring** around their avatars, and Saved Messages hides the `✓` tick.
- [ ] Active Sessions display accurate Persian relative dates (`امروز` / `دیروز` / date + time).
