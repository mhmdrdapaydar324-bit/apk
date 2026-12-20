# Cardinal Messenger Android — Channel Preview Mode (No Auto-Join), Strict Member Privacy & Video QA Fixes (v3.4.4)

> **Instructions for the AI Coding Assistant:**
> The Cardinal Messenger Android app (v3.4.3) is running smoothly and the **backend server (`https://best-zone.ir/messenger/api/v1/`) has just been updated to v3.4.2** with:
> 1. Strict server-side Channel & Group member-list privacy (`can_view_members`, `can_view_admins` booleans returned on every chat in `GET /chats` and `GET /chats/{id}`, and `members: []` enforced for regular channel subscribers and restricted group members).
> 2. A brand-new read-only public preview endpoint **`GET /api/v1/chats/{id}/preview`** + read-only preview pagination support in **`GET /api/v1/chats/{id}/messages`** (`is_preview: true`) so users can browse public channels/groups BEFORE joining!
>
> **DO NOT rewrite working screens, Room cache, performance optimizations, or v3.4.3 fixes.** Apply **ONLY** the 6 surgical upgrades below.

---

## Fix 1 — Public Channel & Group Preview Mode BEFORE Joining (NO Auto-Join on Click!)
**Observed bug:** In Explore (`کاوش گروه‌ها و کانال‌ها`), Global Search (`نتایج سراسری`), and `@username` resolution, tapping a public channel that the user has NOT joined yet immediately calls `POST /chats/{id}/join` and silently subscribes them!

**Exact Telegram-style behavior to implement:**
1. **Add Retrofit API method** for the new backend endpoint:
   ```kotlin
   @GET("chats/{id}/preview")
   suspend fun previewPublicChat(
       @Path("id") chatId: Long,
       @Query("limit") limit: Int = 25
   ): ApiResponse<PublicChatPreviewResponse>
   ```
   Where `PublicChatPreviewResponse` contains:
   - `is_member: Boolean`
   - `is_preview: Boolean`
   - `chat: ChatDto?` (includes `title`, `type`, `description`, `channel_username`, `avatar_url`, `avatar_color`, `member_count`, `is_verified_blue`, `is_premium_yellow`, `yellow_badge_expires_at`, `can_view_members = false`, `can_view_admins = false`, `can_post = false`)
   - `messages: List<MessageDto>` (the latest posts of the public channel, or public group if `history_visible == true`)
   - `has_more: Boolean`, `oldest_id: Long?`, `newest_id: Long?`
2. **NEVER auto-join on tapping a channel/group row:**
   - In **Explore (`کاوش`)**:
     - Tapping the channel/group row (when `!isJoined`) navigates to `ChatScreen(chatId = item.id, isPreview = true)` — **NO `POST /chats/{id}/join` call!**
     - Change the trailing action pill for non-joined channels/groups from auto-join to `"مشاهده"` / `"پیش‌نمایش"` (or if keeping `"عضویت"` on the small pill, ONLY the pill joins while tapping anywhere else on the card opens **Preview Mode**; even cleaner: tapping the card OR `"مشاهده"` opens Preview Mode so users NEVER accidentally join without seeing the channel first!).
   - In **Global Search (`نتایج سراسری`)** and **`@username` links**:
     - If `!isMember`, open `ChatScreen(chatId = id, isPreview = true)` instead of calling `joinChannel()` automatically!
3. **Preview Mode inside `ChatScreen(chatId, isPreview = true)`:**
   - Load initial header & messages from `GET /api/v1/chats/{id}/preview`.
   - Support scrolling up to read older posts via `GET /api/v1/chats/{id}/messages?before_id={oldestId}&limit=30` (the backend v3.4.2 now allows read-only preview pagination for public channels and visible-history public groups without joining!).
   - Do **NOT** save preview messages into the user's active Room `chats` list, do **NOT** call `POST /chats/{id}/read`, do **NOT** run `POST /typing`, and hide/disable reactions/reply/composer!
   - Replace the bottom composer bar with a sleek, prominent full-width Material 3 **Join Bar**:
     - Button label: **`عضویت در کانال`** (for channels) or **`عضویت در گروه`** (for groups), primary accent color, `52.dp` height, rounded pill/surface bar with `navigationBarsPadding()`.
     - Tapping **`عضویت در کانال`** calls `POST /api/v1/chats/{id}/join`, refreshes `/chats`, flips `isPreview = false` seamlessly in place, and reveals the normal subscribed bottom bar (`"فقط مدیران کانال مجاز به انتشار پست هستند"` for channels, or the message composer for groups)!
   - Pressing Back without tapping Join exits cleanly — the user is NOT joined and the channel does NOT appear in their chat list.
   - Tapping the header in Preview Mode shows a clean read-only info sheet/screen (avatar with badges/rings, title, `@username`, description, subscriber count, and a **`عضویت در کانال`** button — NO member list, NO invite link, NO mute/leave!).

---

## Fix 2 — Strict Channel & Group Member-List Privacy Enforcement (Synced 1:1 with Backend v3.4.2!)
**Observed bug:** In Channel Info (`اطلاعات کانال`), a **regular subscriber** (`role == "member"`) could previously see the `اعضا` tab and view the owner & other subscribers!

**Exact rules to enforce across `ChatDto`, `ChatEntity`, and `ChatInfoScreen`:**
1. **Parse & persist the two new backend fields** from `GET /chats` and `GET /chats/{id}`:
   - `@SerializedName("can_view_members") val canViewMembers: Boolean? = null`
   - `@SerializedName("can_view_admins") val canViewAdmins: Boolean? = null`
   (Fallback if null from legacy cache: for `channel` → `myRole == "owner" || (myRole == "admin" && myPerms.canViewMembers)`; for `group` → `myRole == "owner" || (myRole == "admin" && myPerms.canViewMembers) || (myRole == "member" && memberPerms.canViewMembers)`.)
2. **Channel Info (`type == "channel"`):**
   - **Regular subscriber (`myRole == "member"`):**
     - `canViewMembers` is ALWAYS `false`, `canViewAdmins` is ALWAYS `false`.
     - **COMPLETELY HIDE** the `اعضا / مشترکین` tab, the `مسدودشده‌ها` tab, the `افزودن عضو` quick button, the `ویرایش` pencil icon, and the `لینک دعوت اختصاصی` card!
     - Default and only visible content tab: **`رسانه‌های اشتراکی`** (plus `فایل‌ها`/`لینک‌ها` if present).
   - **Channel Owner (`myRole == "owner"`):** Full access (`مشترکین`, `رسانه‌های اشتراکی`, `مسدودشده‌ها`, `افزودن عضو`, `لینک دعوت`, `ویرایش`).
   - **Channel Admin (`myRole == "admin"`):** Strictly check each permission:
     - Show `مشترکین` tab ONLY if `canViewMembers || canViewAdmins` (label it `مدیران` if only `canViewAdmins && !canViewMembers`).
     - Show `مسدودشده‌ها` tab ONLY if `myPermissions.canRestrictMembers == true`.
     - Show `افزودن عضو` button ONLY if `myPermissions.canInviteUsers == true`.
     - Show `لینک دعوت اختصاصی` ONLY if `chat.canViewInviteLink == true` (and `بازتولید لینک` ONLY if `chat.canManageInviteLink == true`).
     - Show `ویرایش` pencil icon ONLY if `myPermissions.canChangeInfo == true`.
3. **Group Info (`type == "group"`):**
   - **Owner:** Full access to all tabs & settings.
   - **Admin:** Strictly follow `canViewMembers`, `canViewAdmins`, and all granular `myPermissions` flags (`canChangeInfo`, `canInviteUsers`, `canInviteViaLink`, `canRestrictMembers`, `canPromoteMembers`).
   - **Regular member (`myRole == "member"`):**
     - Strictly follow `chat.canViewMembers` and `chat.canViewAdmins` (controlled by the group's `member_permissions`!):
       - If `!canViewMembers && !canViewAdmins`: **COMPLETELY HIDE** the `اعضا` tab and default immediately to **`رسانه‌های اشتراکی`**!
       - If `!canViewMembers && canViewAdmins`: show tab labeled **`مدیران (${members.size})`** (backend returns only owners & admins).
       - If `canViewMembers`: show tab labeled **`اعضا (${chat.memberCount})`** with the backend-filtered list.
     - Show `افزودن عضو` button ONLY if `chat.memberPermissions.canAddMembers == true`.
     - Show `لینک دعوت اختصاصی` card ONLY if `chat.canViewInviteLink == true` (never show `بازتولید لینک` to regular members).
     - NEVER show `مسدودشده‌ها` tab or `ویرایش` pencil icon to regular members.
4. **Add Group Member Permissions Editor inside Group Settings (`تنظیمات گروه`):**
   - When Owner (or Admin with `canChangeInfo` / `canRestrictMembers`) opens **Group Settings** (`type == "group"` ONLY — **NEVER show for channels!**), include a clean **`دسترسی‌های اعضای عادی گروه`** section with 4 switches bound to `PUT /api/v1/chats/{id}` (`member_permissions`):
     - `مشاهده لیست اعضا` (`can_view_members`)
     - `مشاهده لیست مدیران` (`can_view_admins`)
     - `ارسال پیام` (`can_send_messages`)
     - `افزودن عضو جدید` (`can_add_members`)

---

## Fix 3 — Hide `⋮` Management Menu on Your Own Row & Owner Row (`ChatInfoScreen`)
**Observed in video (`اطلاعات کانال` where `MHP` is `مدیر`):**
The `⋮` (MoreVert) management button was rendered next to **`MHP`'s own row**!

**Exact fix:**
Only show the `⋮` button on a member row when ALL of these are true:
1. `member.id != currentUserId` (NEVER show management actions on yourself!)
2. `member.role != "owner"` (NEVER show kick/ban/demote on the group/channel owner!)
3. Current user actually has at least one moderation action allowed over this member:
   - `myRole == "owner"` OR
   - `(myRole == "admin" && (myPermissions.canPromoteMembers || (myPermissions.canRestrictMembers && member.role == "member")))`
- Tapping any other member's row directly (outside `⋮`) opens their profile / starts a private chat.

---

## Fix 4 — Bulletproof Avatar Initials Fallback (Fix `پوریا` Blank Blue Circle)
**Observed in video (`اطلاعات گروه → اعضا`):**
Member `پوریا` STILL displays a solid blank blue circle with NO letter `پ`! (This happens when `avatar_url` is a slow/broken/empty/transparent image or `AsyncImage` hides the initials prematurely.)

**Exact fix in `CardinalAvatar`:**
- Inside the clipped circle `Box(Modifier.clip(CircleShape).background(avatarColor))`:
  1. **ALWAYS render the crisp white initials `Text`** (`getInitials(name)` — e.g. `"پ"` for `"پوریا"`) as the **base layer** inside the `Box`.
  2. Render `AsyncImage` **on top** of the initials ONLY when `!avatarUrl.isNullOrBlank()`, using `ContentScale.Crop` and `Modifier.fillMaxSize()`.
  3. Only hide the underlying initials if `painterState is AsyncImagePainter.State.Success` **AND** the loaded image has `intrinsicSize.width > 1f && intrinsicSize.height > 1f` (or simply keep initials behind an opaque loaded image — if the image fails, is loading, or is transparent, `"پ"` stays 100% visible and NEVER renders a blank circle!).

---

## Fix 5 — Fix Truncated `@support` Chat Header Title (`پشتیبانی رس...`)
**Observed in video (`@support` chat screen):**
In the TopAppBar, placing the wide `ربات رسمی` pill on the same line as `پشتیبانی رسمی کاردینال` + Blue Tick + Search + `⋮` truncated the title to `پشتیبانی رس...`.

**Exact fix in `ChatScreen` TopAppBar when `isSupportBot == true`:**
- **Line 1:** `پشتیبانی رسمی کاردینال` + Official Blue Checkmark (`maxLines = 1`, crisp full visibility without ellipsis!).
- **Line 2 (subtitle):** Compact `ربات رسمی` blue-tinted pill + `اطلاعیه‌های امنیتی و مدیریت` (`11.sp`, single line with ellipsis if narrow).

---

## Fix 6 — Eliminate `"پروفایل کاربر"` Skeleton Flash When Opening Channel/Group Info
**Observed in video (3 times when tapping Channel/Group header):**
Navigating to `ChatInfoScreen` briefly flashed a loading screen with the wrong TopAppBar title **`پروفایل کاربر`** before switching to `اطلاعات کانال` / `اطلاعات گروه`.

**Exact fix:**
- Pass `chatType: String` (`"channel"`, `"group"`, `"private"`, `"saved"`) in the navigation arguments to `ChatInfoScreen` AND initialize the screen's `StateFlow` immediately from the cached `ChatEntity` in Room/Repository before `GET /chats/{id}` finishes refreshing!
- TopAppBar title is ALWAYS immediately accurate (`"اطلاعات کانال"` for channel, `"اطلاعات گروه"` for group, `"پروفایل کاربر"` for private) with ZERO skeleton flash!

---

## Verification Checklist
- [ ] Tapping a non-joined public channel in **Explore** or **Global Search** opens **Preview Mode** (showing recent posts + sticky **`عضویت در کانال`** button) and NEVER auto-joins; pressing Back does NOT subscribe the user.
- [ ] Tapping **`عضویت در کانال`** subscribes cleanly and transitions smoothly into subscribed view.
- [ ] Opening `اطلاعات کانال` as a **regular subscriber** completely hides the `اعضا / مشترکین` tab, `مسدودشده‌ها`, `افزودن عضو`, and `لینک دعوت` (shows `رسانه‌های اشتراکی` by default).
- [ ] In a **group**, toggling `مشاهده لیست اعضا` / `مشاهده لیست مدیران` in Group Settings immediately controls whether regular members see the `اعضا` / `مدیران` tab.
- [ ] In Channel/Group Info members list, `⋮` NEVER appears on your own row (`MHP`) or on the owner row.
- [ ] `پوریا` and all members with missing/broken avatars ALWAYS show crisp white initials (`پ`), never a blank circle.
- [ ] `@support` chat header displays full `پشتیبانی رسمی کاردینال` + Blue Tick cleanly on line 1.
- [ ] Opening Channel/Group Info NEVER flashes `"پروفایل کاربر"`.
