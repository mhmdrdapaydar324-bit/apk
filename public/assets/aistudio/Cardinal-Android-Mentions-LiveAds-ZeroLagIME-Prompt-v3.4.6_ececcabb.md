# Cardinal Messenger (کاردینال) — Android Engineering Prompt v3.4.6 (Unified & Complete)
## Focus:
1. **Channel Preview Join & Resilient Server Error Handling** (fixing the red MySQL/config banner + duplicate request bursts)
2. **Persian ZWNJ Hashtags, English Hashtag Bidi Direction & Smart File Attachment Cards** (fixing `#...می|کشد`, `...#` flip, and generic `file` label)
3. **Live `@` Reply/Mention Tagging & Badge Sync** (chat list `@` badge + floating `@` jump FAB + bubble highlight + `@` notification)
4. **Live Ads In-App Deep-Linking** (`@username` handles + private `#join=...` invite previews + external web URLs)
5. **Telegram-Grade Zero-Lag Keyboard & IME↔Emoji Swap** (eliminating keyboard open lag & IME-open → Emoji-tap bounce/jank completely)
6. **Full Android Bug Sweep & Hardening**

> **Target Backend / Web Baseline**: Cardinal Messenger Server **v3.4.5** (`best-zone-messenger.zip` — **must be uploaded to server alongside this Android update** so `Schema::VERSION = '3.4.5'` auto-migrates `chat_members.last_read_mention_message_id`, hardens `joinChannel()`, and removes all raw server path leaks).
> **Audience**: Android Jetpack Compose / Kotlin Engineer or Coding Agent working on the existing Cardinal Messenger Android repository (building on v3.4.5).
> **Strict Rule**: Do NOT refactor unrelated screens or break existing working flows. Implement every requirement below cleanly, verify on a real Android device or emulator (API 29–35), and ensure `./gradlew assembleDebug` compiles with zero errors.

---

## 0. Backend v3.4.5 API Contract Reference (Exact Schema)

Keep `Json { ignoreUnknownKeys = true; coerceInputValues = true }` on your serializer and ensure DTOs match these exact v3.4.5 server fields:

1. **Unread Mentions & Replies (`GET /api/v1/chats`, `GET /api/v1/sync`, `POST /api/v1/chats/{id}/mentions/read`)**:
   - Backend v3.4.5 auto-migrates `chat_members.last_read_mention_message_id`, uses `INSTR()` instead of `LIKE`, strips invisible Persian ZWNJ/bidi characters (`\u200B-\u200F`, `\u202A-\u202E`, `\u2066-\u2069`) before matching `@username`, and self-heals on `joinChannel()` / `joinByInviteCode()` / `markMentionsRead()`.
   - `GET /api/v1/chats` returns on every chat object:
     ```json
     "unread_mentions_count": 2,
     "unread_mention_message_ids": [502, 505]
     ```
   - `GET /api/v1/sync` returns at top level:
     ```json
     "unread_mentions_by_chat": {
       "10": { "count": 2, "message_ids": [502, 505] }
     }
     ```
   - Every message's `reply_to` includes `"sender_id"` (`Long`):
     ```json
     "reply_to": {
       "id": 701,
       "sender_id": 10,
       "sender_name": "MHP",
       "body": "سلام همه"
     }
     ```
   - Mark mentions read up to a message ID:
     - `POST /api/v1/chats/{chatId}/mentions/read` with body `{ "message_id": 502 }` (server accepts both `message_id` and `up_to_message_id`, or empty body to mark all mentions read).

2. **Live Ads In-App Deep-Linking (`GET /api/v1/ads/active` & `GET /api/v1/sync` → `active_ads`)**:
   - Every ad object returns:
     ```json
     {
       "id": 4,
       "title": "عضویت در کانال ویژه",
       "description": "محتوای اختصاصی",
       "image_url": "https://...",
       "target_url": "@dhkugh",
       "target_kind": "mention",
       "target_handle": "dhkugh",
       "target_invite_code": null
     }
     ```
     Where `target_kind` is `"mention"` | `"invite"` | `"external"`.

3. **Private Invite Link Read-Only Preview (`GET /api/v1/chats/invite/{code}`)**:
   - Read-only preview (does NOT auto-join!):
     ```json
     {
       "success": true,
       "data": {
         "is_member": false,
         "is_preview": true,
         "invite_code": "privVIP77",
         "chat": {
           "id": 404,
           "type": "channel",
           "is_public": false,
           "title": "کانال خصوصی VIP",
           "member_count": 77,
           "description": "دعوت‌شده با لینک خصوصی",
           "avatar_url": null,
           "avatar_color": "#2B5278"
         },
         "messages": [ /* up to 6 recent posts when type == "channel" */ ]
       }
     }
     ```
   - Explicit join happens ONLY on tap **"عضویت در کانال/گروه"** → `POST /api/v1/chats/invite/{code}`.

4. **Standardized Server Error Codes (v3.4.5)**:
   - HTTP `503` + `code = "SERVICE_BUSY"` → transient server/MySQL load (safe to retry once after 500ms backoff!).
   - HTTP `500` + `code = "DATABASE_ERROR"` or `"DATABASE_QUERY_ERROR"` → clean Persian error message (no internal server paths).

---

## 1. Fix #1 — Channel Preview Join Flow, Error Sanitizer & Connection-Burst Prevention (From Screenshot)

### Problem Observed in Screenshot
Inside the public **Channel Preview Screen**, tapping **"عضویت در کانال"** showed a red error banner leaking a raw server path (`خطا در ارتباط با پایگاه داده MySQL... /home/bzhpbuxh/messenger_db_config.php`). On the server side, v3.4.5 fixed both the missing `last_read_mention_message_id` migration in `joinChannel()` and removed all server path leaks; on Android we must harden the preview + join + error UX as well.

### Required Implementation
1. **Channel Preview Screen Request Discipline (Prevent Shared-Hosting Burst Load)**:
   - While `isPreview == true` (non-member viewing a public channel or private invite preview):
     - **NEVER** call `POST /chats/{id}/read`, `POST /chats/{id}/mentions/read`, `POST /chats/{id}/typing`, or `GET /chats/{id}/messages` (unless explicitly paginating older preview posts via `before_id`!).
     - Use the messages already returned by `GET /chats/{id}/preview` or `GET /chats/invite/{code}` directly.
     - Keep background `/sync` polling strictly single-flight (never overlapping two `/sync` calls concurrently) with a minimum interval of `2500–3500ms` so cPanel `max_user_connections` is never saturated.
2. **Smooth, Double-Tap-Safe `عضویت در کانال / گروه` Button**:
   - Guard with `var isJoining by remember { mutableStateOf(false) }` — show a compact `CircularProgressIndicator` inside the button and disable clicks while `POST /chats/{id}/join` or `POST /chats/invite/{code}` is in flight.
   - If the request returns HTTP `503` (`SERVICE_BUSY`) or a transient `IOException`, automatically retry **once** after `500ms` before showing an error banner.
   - On success: atomically upsert the returned `chat` into Room `chats`, switch `isPreview = false` in-place (keeping already-loaded messages on screen with ZERO flash!), hide the purple Join CTA, and reveal the regular channel bottom bar (Mute/Unmute or Composer if owner/admin).
3. **Central `ErrorMessageMapper` (Never Show Raw Paths / SQL / Stack Traces to Users)**:
   - Add a central API error sanitizer used by all snackbars/banners:
     - If HTTP status is `503` or `errorCode == "SERVICE_BUSY"` → `"سرور موقتاً شلوغ است. لطفاً چند لحظه بعد دوباره تلاش کنید."`
     - If raw message contains filesystem paths (`/home/`, `.php`, `SQLSTATE`, `PDOException`, `Exception:`) → replace with `"خطای موقت در ارتباط با سرور. لطفاً دوباره تلاش کنید."` (log the original error with `Log.w` in debug builds only).

---

## 2. Fix #2 — Persian ZWNJ Hashtags, English Hashtag Bidi Direction & Smart File Attachment Cards (From Screenshot)

### Problems Observed in Screenshot
1. **Broken Persian Hashtag**: `#شیطان_آسمانی_برج_را_به_خاک_و_خون_می‌کشد` turned blue ONLY up to `می` and left `کشد` unlinked white because the hashtag regex missed Persian ZWNJ (نیم‌فاصله `\u200C`) and capped length at 40 chars!
2. **Flipped English Hashtag**: `#The_Heavenly_Demon_Wrecks_the_Tower` rendered backwards as `The_Heavenly_Demon_Wrecks_the_Tower#` inside RTL bubbles!
3. **Generic `"file"` Attachment Title**: File cards showed literal `"file"` and `"FILE • باز کردن / دانلود"` instead of a meaningful name, format badge, and file size!

### Required Implementation

#### 2.1 Persian ZWNJ + Cyrillic + Long Hashtag Regex + Bidi Fix
Update your message text parser (running on `Dispatchers.Default`, see Section 5):
```kotlin
object MessageEntityParser {
    // Supports Persian (incl. ZWNJ \u200C & Persian digits), Cyrillic/Russian, English, up to 80 chars
    val HASHTAG_REGEX = Regex("(?<=^|[\\s\\n>])#([A-Za-z0-9_\\u0600-\\u06FF\\u0400-\\u04FF\\u200C]{2,80})")
    private val HAS_RTL_CHAR = Regex("[\\u0600-\\u06FF\\u0590-\\u05FF]")

    fun cleanHashtag(rawBody: String): String = rawBody.trimEnd('\u200C')

    fun isLtrOnlyTag(tagWithoutHash: String): Boolean = !HAS_RTL_CHAR.containsMatchIn(tagWithoutHash)
}
```
- When building `AnnotatedString` for a message bubble:
  - Strip any trailing `\u200C` from the matched tag (`#شیطان_آسمانی_برج_را_به_خاک_و_خون_می‌کشد` remains ONE unbroken clickable blue `#` hashtag!).
  - For **Latin/Cyrillic-only hashtags** (where `isLtrOnlyTag(tag) == true`), wrap the displayed text in Unicode **Left-to-Right Isolate** marks (`"\u2066#$tag\u2069"`) inside `AnnotatedString` while storing the clean `"#$tag"` in the `StringAnnotation(tag = "HASHTAG", annotation = "#$tag")` — this guarantees `#The_Heavenly_Demon_Wrecks_the_Tower` ALWAYS renders with `#` on the LEFT even inside an RTL Persian paragraph!
  - Same LRI isolation (`"\u2066@$handle\u2069"`) for `@username` mentions so `@` never flips to the right in RTL sentences!

#### 2.2 Smart File Attachment Card (`file_link`)
Update the File Attachment composable & `MessageUiModel` mapper:
```kotlin
object FileDisplayHelper {
    private val GENERIC_NAMES = setOf("file", "download", "dl", "view", "get", "open", "uc", "index.php", "attachment")

    fun resolveDisplayName(filename: String?, url: String?): String {
        val clean = filename?.trim().orEmpty()
        if (clean.isNotEmpty() && clean.lowercase() !in GENERIC_NAMES) {
            return clean
        }
        // Try query parameters (?filename=..., ?file=..., ?name=...)
        if (!url.isNullOrBlank()) {
            runCatching {
                val uri = Uri.parse(url)
                for (key in listOf("filename", "file_name", "file", "name", "title")) {
                    val v = uri.getQueryParameter(key)?.trim().orEmpty()
                    if (v.isNotEmpty() && v.lowercase() !in GENERIC_NAMES) return v
                }
                val host = uri.host?.removePrefix("www.").orEmpty()
                if (host.isNotEmpty()) return "فایل پیوست ($host)"
            }
        }
        return "فایل پیوست"
    }

    fun resolveExtensionBadge(format: String?, displayName: String, url: String?): String {
        val extFromName = displayName.substringAfterLast('.', "").takeIf { it.length in 1..6 && it.all(Char::isLetterOrDigit) }
        val fmt = format?.trim()?.takeIf { it.isNotEmpty() && it.lowercase() !in setOf("unknown", "file") }
        val extFromUrl = url?.substringBefore('?')?.substringAfterLast('.', "")?.takeIf { it.length in 1..6 && it.all(Char::isLetterOrDigit) }
        return (extFromName ?: fmt ?: extFromUrl ?: "FILE").uppercase()
    }

    fun formatBytesPersian(bytes: Long?): String? {
        if (bytes == null || bytes <= 0L) return null
        return when {
            bytes < 1024L -> "$bytes بایت"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }
}
```
- Render the file title with `maxLines = 1, overflow = TextOverflow.Ellipsis` using `resolveDisplayName(...)`.
- Render the subtitle cleanly as:
  - If `sizeBytes > 0`: `"$extBadge • $formattedSize • دانلود / باز کردن"` (e.g., `PDF • 12.4 MB • دانلود / باز کردن`)
  - Otherwise: `"$extBadge • باز کردن / دانلود"`
- When sending a `file_link` message, also allow passing optional `media_filename` in the POST payload if the user or picker knows the filename.

---

## 3. Fix #3 — Group Reply & `@username` Tagging (`@` Badge + Jump FAB + Highlight + Notification)

### Problem
When someone in a group replies to the current user's message OR mentions `@my_username`, the normal notification arrives, but the user is not reliably tagged with the `@` badge on the chat list, the floating `@` jump button inside the group, the highlighted bubble, or a mention-tagged notification.

### Required Implementation

#### 3.1 DTO, Room & Sync State Wiring
1. Ensure `ReplyToDto` includes:
   ```kotlin
   @SerialName("sender_id") val senderId: Long? = null
   ```
2. Ensure `ChatDto`, `ChatEntity`, and UI `ChatSummary` all carry:
   ```kotlin
   @SerialName("unread_mentions_count") val unreadMentionsCount: Int = 0,
   @SerialName("unread_mention_message_ids") val unreadMentionMessageIds: List<Long> = emptyList()
   ```
   *(Persist in Room with a clean `Migration` adding `unread_mentions_count INTEGER NOT NULL DEFAULT 0` and `unread_mention_message_ids TEXT NOT NULL DEFAULT ''`).*
3. Ensure `SyncResponseDto` parses:
   ```kotlin
   @SerialName("unread_mentions_by_chat")
   val unreadMentionsByChat: Map<String, UnreadMentionsBucketDto>? = null

   @Serializable
   data class UnreadMentionsBucketDto(
       val count: Int = 0,
       @SerialName("message_ids") val messageIds: List<Long> = emptyList()
   )
   ```
4. **Apply `unread_mentions_by_chat` on EVERY `/sync` tick**:
   - Update every chat's `unreadMentionsCount` and `unreadMentionMessageIds` directly from `unreadMentionsByChat` (resetting to `0` / `emptyList()` for chats not present in a non-null map, unless a brand-new message in `new_messages` of that same tick matched locally).

#### 3.2 Local Defensive Mention & Reply Matcher (Persian ZWNJ-Safe!)
```kotlin
object MentionMatcher {
    private val INVISIBLE_MARKS = Regex("[\u200B-\u200F\u202A-\u202E\u2066-\u2069\uFEFF]")
    private val MENTION_REGEX = Regex("(?<![a-zA-Z0-9_])@([a-zA-Z0-9_]{2,64})(?![a-zA-Z0-9_])")

    fun normalizeForMatch(text: String): String = INVISIBLE_MARKS.replace(text, " ")

    fun containsUsernameMention(body: String?, myUsername: String?): Boolean {
        if (body.isNullOrBlank() || myUsername.isNullOrBlank()) return false
        val cleanHandle = myUsername.trimStart('@').trim().lowercase()
        if (cleanHandle.length < 2) return false
        val normalized = normalizeForMatch(body)
        return MENTION_REGEX.findAll(normalized).any {
            it.groupValues[1].lowercase() == cleanHandle
        }
    }

    fun isReplyOrMentionToMe(
        chatType: String,
        senderId: Long,
        body: String?,
        replyToSenderId: Long?,
        myUserId: Long,
        myUsername: String?
    ): Boolean {
        if (chatType != "group") return false
        if (senderId == myUserId) return false
        if (replyToSenderId != null && replyToSenderId == myUserId) return true
        return containsUsernameMention(body, myUsername)
    }
}
```
- When `/sync` delivers `new_messages`, if `MentionMatcher.isReplyOrMentionToMe(...)` is true and the user is NOT viewing the bottom of that chat, immediately append `msg.id` into `unreadMentionMessageIds` (deduped & sorted) for zero-delay `@` badge display.

#### 3.3 Chat List `@` Badge UI
- In `ChatListItem`, next to the unread count pill, render a dedicated **circular Telegram-blue `@` badge** (`#3390EC`, `22.dp` circle, bold white `@`) whenever `chat.unreadMentionsCount > 0`.
- Render the `@` badge even when `chat.unreadCount == 0` OR when the group is muted!

#### 3.4 Floating `@` Jump FAB Inside `ChatScreen`
- Stack a circular `@` FAB directly above the scroll-to-bottom FAB (bottom-end of message list, above composer) whenever `activeChat.unreadMentionsCount > 0` with a compact count pill (`1`, `2`, `99+`).
- On tap:
  1. Take the **oldest** unread mention ID (`unreadMentionMessageIds.first()`).
  2. Smooth-scroll `LazyColumn` to that message (loading older `before_id` pages up to 5 pages if not yet in memory) and flash-highlight the bubble for 1.8s.
  3. Call `POST /api/v1/chats/{chatId}/mentions/read` with `{ "message_id": targetId }` and optimistically prune all IDs `<= targetId`.
- **Auto-clear on scroll**: Use `snapshotFlow { lazyListState.layoutInfo.visibleItemsInfo }.debounce(350)` (NEVER per-frame!) to mark visible unread mention IDs read automatically.

#### 3.5 In-Bubble Highlighting & Mention-Aware Notifications
- In `MessageUiModel` (pre-computed on `Dispatchers.Default`):
  - Highlight own `@myUsername` with a distinct blue pill `SpanStyle(color = Color(0xFF93C5FD), background = Color(0x383390EC), fontWeight = FontWeight.Bold)` (light theme: `color = Color(0xFF1D4ED8), background = Color(0x242563EB)`).
  - Draw a subtle `3.dp` primary-blue vertical accent edge via `Modifier.drawBehind` on incoming group bubbles where `isMentionOrReplyToMe == true` (zero extra layout nodes!).
- When firing a notification for an incoming group message:
  - Reply to me → **`@ ${senderName} به پیام شما در «${chatTitle}» پاسخ داد`**
  - Mention `@me` → **`@ ${senderName} شما را در «${chatTitle}» تگ کرد`**
  - Deliver with high importance even if regular group alerts are muted (unless user explicitly muted mentions).

---

## 4. Fix #4 — Live Ads In-App Deep-Linking (`@username` Handles + Private Invite Links + External Web URLs)

### Problem
Live Ads currently open `target_url` only in an external browser. Admin Panel v3.4.5 now lets the owner enter `@username` handles (channels, groups, users) and private invite links (`#join=...`, `join:...`, `https://...#join=...`). Clicking these ads on Android MUST open directly **inside the Cardinal app**!

### Required Implementation

#### 4.1 Update `AdDto` & Add Unified `AdTargetParser`
```kotlin
@Serializable
data class AdDto(
    val id: Long,
    val title: String,
    val description: String? = null,
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("target_url") val targetUrl: String = "",
    @SerialName("target_kind") val targetKind: String? = null,        // "mention" | "invite" | "external"
    @SerialName("target_handle") val targetHandle: String? = null,
    @SerialName("target_invite_code") val targetInviteCode: String? = null
)

sealed interface AdDestination {
    data class Mention(val handle: String) : AdDestination
    data class Invite(val code: String) : AdDestination
    data class External(val url: String) : AdDestination
}

object AdTargetParser {
    private val HANDLE_ONLY = Regex("^#?@([a-zA-Z0-9_]{2,64})$")
    private val INVITE_PREFIX = Regex("^(?:#join=|join:)([A-Za-z0-9_-]{6,64})$", RegexOption.IGNORE_CASE)
    private val URL_JOIN_HASH = Regex("#join=([A-Za-z0-9_-]{6,64})(?:[&#/?]|$)", RegexOption.IGNORE_CASE)
    private val URL_HANDLE_HASH = Regex("#@([a-zA-Z0-9_]{2,64})(?:[&#/?]|$)")

    fun parse(ad: AdDto): AdDestination {
        when (ad.targetKind) {
            "mention" -> ad.targetHandle?.takeIf { it.isNotBlank() }?.let { return AdDestination.Mention(it) }
            "invite" -> ad.targetInviteCode?.takeIf { it.isNotBlank() }?.let { return AdDestination.Invite(it) }
        }
        val raw = ad.targetUrl.trim()
        HANDLE_ONLY.matchEntire(raw)?.let { return AdDestination.Mention(it.groupValues[1]) }
        INVITE_PREFIX.matchEntire(raw)?.let { return AdDestination.Invite(it.groupValues[1]) }
        if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
            URL_JOIN_HASH.find(raw)?.let { return AdDestination.Invite(it.groupValues[1]) }
            URL_HANDLE_HASH.find(raw)?.let { return AdDestination.Mention(it.groupValues[1]) }
        }
        return AdDestination.External(raw)
    }
}
```

#### 4.2 Add `GET /api/v1/chats/invite/{code}` to API Service
```kotlin
@GET("chats/invite/{code}")
suspend fun previewInviteCode(@Path("code") code: String): ApiResponse<InvitePreviewDto>

@POST("chats/invite/{code}")
suspend fun joinByInviteCode(@Path("code") code: String): ApiResponse<JoinChatResponseDto>
```

#### 4.3 Ad Banner Click Flow (ZERO External Browser for Internal Links!)
On Live Ad tap:
1. Fire `POST /api/v1/ads/{id}/click` asynchronously on `Dispatchers.IO` (fire-and-forget, never blocking UI!).
2. Branch on `AdTargetParser.parse(ad)`:
   - **`AdDestination.Mention(handle)`** → Call `GET /api/v1/resolve/{handle}`:
     - `entity_type == "user"` → open Saved Messages (if `is_self`) or direct private chat with `user.id`.
     - `entity_type == "group" | "channel"` + `is_member == true` → upsert & open `ChatScreen(chat.id)` directly.
     - `entity_type == "group" | "channel"` + `is_banned == true` → show toast/snackbar.
     - `entity_type == "group" | "channel"` + `is_member == false` → open **In-App Preview Screen/Sheet** (`GET /api/v1/chats/{id}/preview`) with explicit **"عضویت در کانال/گروه"** button.
   - **`AdDestination.Invite(code)`** → Call **`GET /api/v1/chats/invite/{code}`**:
     - If `is_member == true` → upsert & open `ChatScreen(chat.id)` directly.
     - If `is_member == false` → open **In-App Private Invite Preview Screen/Sheet** showing avatar, title, private badge (`کانال خصوصی` / `گروه خصوصی`), member count, description, recent posts (for channels), and explicit **"عضویت در کانال/گروه"** button (`POST /api/v1/chats/invite/{code}`).
     - **CRITICAL**: Do NOT write previewed non-member chats into the Room `chats` table until explicit Join succeeds!
   - **`AdDestination.External(url)`** → Open Chrome Custom Tabs / `ACTION_VIEW` wrapped in `runCatching`.
3. Also route tapped `#join=CODE` invite links inside chat messages and incoming `Intent.ACTION_VIEW` deep-links through this exact `GET /chats/invite/{code}` preview flow!

---

## 5. Fix #5 — Eliminate Android Keyboard Open Lag AND IME-Open → Emoji-Button Click Lag (Telegram-Grade Architecture)

### Root Causes Diagnosed
1. **Keyboard open jank**:
   - `windowSoftInputMode="adjustResize"` combined with Compose `imePadding()` causes double WindowManager + Compose resize passes.
   - Reading `WindowInsets.ime` inside `ChatScreen`'s top-level composable recomposes `ChatScreen` and EVERY visible `MessageBubble` on all 15–18 frames of the 250ms keyboard animation!
   - Running regex URL/mention/hashtag parsing or `SimpleDateFormat` inside `@Composable fun MessageBubble` multiplies per-frame main-thread cost 10×.
2. **Severe lag / jump when tapping Emoji icon while Keyboard is ALREADY open**:
   - Calling `keyboardController.hide()` + `showEmoji = true` either **stacks** IME height (300dp) + Emoji height (300dp) = 600dp jump, OR **collapses** IME 300dp → 0dp (`LazyColumn` expands & recomposes extra items) then **expands** Emoji 0dp → 300dp (`LazyColumn` shrinks & disposes them) while simultaneously composing hundreds of emoji views on the main thread!

### Exact Zero-Jank Implementation Blueprint (Follow Every Step!)

#### Step 5.1 — Manifest & Window Configuration (MANDATORY)
In `AndroidManifest.xml`, on `MainActivity`:
```xml
android:windowSoftInputMode="adjustNothing"
```
In `MainActivity.onCreate()`:
```kotlin
enableEdgeToEdge()
WindowCompat.setDecorFitsSystemWindows(window, false)
```
**NEVER** place `.imePadding()` on the root `Scaffold` or root `Column` of `ChatScreen`!

#### Step 5.2 — Persist Exact Device Keyboard Height (`ImeHeightStore`)
```kotlin
class ImeHeightStore(context: Context) {
    private val prefs = context.getSharedPreferences("cardinal_ime_prefs", Context.MODE_PRIVATE)
    private var cachedPx: Int = prefs.getInt("ime_height_px", 0)

    fun getOrDefault(defaultPx: Int): Int = if (cachedPx > 0) cachedPx else defaultPx

    fun saveIfValid(heightPx: Int, minValidPx: Int) {
        if (heightPx >= minValidPx && heightPx != cachedPx) {
            cachedPx = heightPx
            prefs.edit().putInt("ime_height_px", heightPx).apply()
        }
    }
}
```

#### Step 5.3 — Single Unified Bottom Tray (`InputTrayMode` + 0.0px IME↔Emoji Swap)
```kotlin
enum class InputTrayMode { NONE, KEYBOARD, EMOJI }
```
**Exact State Transitions (ZERO pixels of `LazyColumn` or `Composer` movement!)**:
1. **User taps Emoji icon WHILE Keyboard is open (`KEYBOARD` → `EMOJI`)**:
   - Read current `imeBottomPx` (`WindowInsets.ime.getBottom(density)`).
   - Pin `pinnedTrayHeightPx = maxOf(imeBottomPx, imeHeightStore.getOrDefault(default285dpPx))`.
   - Set `trayMode = InputTrayMode.EMOJI` **FIRST** (Emoji Panel mounts inside that exact `pinnedTrayHeightPx` `Box`, positioned behind Android's IME window!).
   - **THEN** call `softwareKeyboardController?.hide()` WITHOUT calling `focusManager.clearFocus()` (keep cursor active so tapped emojis insert cleanly!).
   - **Result**: While the IME slides down over 200ms, the bottom tray height stays **locked at `pinnedTrayHeightPx`** — `ChatComposer` and `LazyColumn` move **0.0 px** and trigger **0 recompositions**!
2. **User taps Keyboard icon or `TextField` WHILE Emoji panel is open (`EMOJI` → `KEYBOARD`)**:
   - Set `holdingHeightForImeOpen = true` (keeps tray height locked at `max(currentImeBottomPx, pinnedTrayHeightPx)` so it NEVER collapses to 0dp while IME slides up!).
   - Set `trayMode = InputTrayMode.KEYBOARD`, call `focusRequester.requestFocus()` + `softwareKeyboardController?.show()`.
   - Release `holdingHeightForImeOpen = false` once `currentImeBottomPx >= pinnedTrayHeightPx * 0.85f` OR after `350ms` timeout.
   - **Result**: Switching back Emoji → Keyboard ALSO has **0.0 px bounce**!
3. **Hardware Back Button while `trayMode == EMOJI`**:
   ```kotlin
   BackHandler(enabled = trayMode == InputTrayMode.EMOJI) {
       trayMode = InputTrayMode.NONE
   }
   ```
4. **Isolated `UnifiedInputTray` (Layout-Phase Sizing — ZERO `ChatScreen` / `MessageList` Recompositions!)**:
```kotlin
@Composable
fun UnifiedInputTray(
    trayMode: InputTrayMode,
    pinnedTrayHeightPx: Int,
    holdingHeightForImeOpen: Boolean,
    imeHeightStore: ImeHeightStore,
    onImeHeightMeasured: (Int) -> Unit,
    onImeOpenedExternally: () -> Unit,
    emojiContent: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val navBottomPx = WindowInsets.navigationBars.getBottom(density)
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val minValidImePx = with(density) { 140.dp.roundToPx() }

    SideEffect {
        if (imeBottomPx >= minValidImePx) {
            imeHeightStore.saveIfValid(imeBottomPx, minValidImePx)
            onImeHeightMeasured(imeBottomPx)
            if (trayMode == InputTrayMode.NONE) {
                onImeOpenedExternally()
            }
        }
    }

    val targetHeightPx = when (trayMode) {
        InputTrayMode.EMOJI -> maxOf(pinnedTrayHeightPx, navBottomPx)
        InputTrayMode.KEYBOARD -> if (holdingHeightForImeOpen) {
            maxOf(imeBottomPx, pinnedTrayHeightPx, navBottomPx)
        } else {
            maxOf(imeBottomPx, navBottomPx)
        }
        InputTrayMode.NONE -> maxOf(imeBottomPx, navBottomPx)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val h = targetHeightPx.coerceAtLeast(0)
                val placeable = measurable.measure(
                    constraints.copy(minHeight = h, maxHeight = h)
                )
                layout(constraints.maxWidth, h) {
                    placeable.placeRelative(0, 0)
                }
            }
    ) {
        if (trayMode == InputTrayMode.EMOJI) {
            emojiContent()
        }
    }
}
```
> **Architecture Rule**: `UnifiedInputTray` sits directly below `ChatComposer` inside the main `Column`, while `MessageList` (`LazyColumn(reverseLayout = true)`) uses `Modifier.weight(1f)`. Because ONLY `UnifiedInputTray` reads `WindowInsets.ime`, `ChatScreen` and `MessageList` NEVER recompose during the 60–120fps keyboard animation!

#### Step 5.4 — Sub-4ms `EmojiPickerPanel` Composition
1. **Static Pre-Built `object EmojiCatalog`**: Pre-allocate categorized `@Immutable data class EmojiCategory(val id: String, val icon: String, val emojis: List<String>)` once at startup (never parse strings/JSON on main thread!).
2. **Single Active Category Tab (~45–70 emojis, NOT 1,500 flat items!)**:
   - Compact category strip (Recent, Smileys, Gestures, Hearts, Objects, Symbols).
   - `LazyVerticalGrid(columns = GridCells.Fixed(8))` where each cell is a plain `Box(Modifier.size(44.dp).clickable(...))` + a single `Text(text = emoji, style = CachedEmojiTextStyle, maxLines = 1)` — **NO** `Card`, **NO** `Surface`, **NO** `IconButton`, **NO** per-cell `remember`!
3. **Async Recent Emojis**: Cache recent emojis in memory; persist asynchronously on `Dispatchers.IO` (`apply()`, NEVER `commit()` on main thread!).

#### Step 5.5 — Zero-Recomposition `ChatScreen` & `MessageList`
1. **Isolate `ChatComposer` input state**: Keep `inputText` / `TextFieldState` inside `ChatComposer` (never pass `inputText` into `ChatScreen` or `MessageList`!). Typing or tapping emojis MUST trigger **0 recompositions** of `MessageList`.
2. **Pre-Compute `@Immutable MessageUiModel` on `Dispatchers.Default` in `ChatViewModel`**:
   - Pre-build `parsedBody: AnnotatedString` (URLs, `@mentions`, `.isMe` pill, ZWNJ-safe `#hashtags`, LTR-isolated English hashtags/mentions), `formattedTime`, `isMentionOrReplyToMe`, `fileDisplayName`, `fileExtBadge`, `fileSizeText`, and `contentType` ONCE off the main thread.
   - Inside `@Composable fun MessageBubble`: **ZERO** `Regex`, **ZERO** `SimpleDateFormat`, **ZERO** `AnnotatedString.Builder`, **ZERO** `Color.parseColor()`!
3. **Stable `LazyColumn` keys & `contentType`**: Always pass `key = { it.stableKey }` and `contentType = { it.contentType }`, avoid expensive per-bubble `Modifier.shadow()`, and provide explicit size hints on Coil `AsyncImage` thumbnails.

---

## 6. Fix #6 — General Android Bug Sweep & Reliability Hardening

Audit and fix every item below:
1. **Deleted Messages Clearing Ghost `@` Badges**: When `/sync` returns `deleted_message_ids`, remove them from local `messages` AND prune them from `unreadMentionMessageIds` (recomputing `unreadMentionsCount`).
2. **`@` Mention Autocomplete Empty-Cache Lock & 2-Char Handles**: On group member fetch failure, do NOT cache an empty list (retry next time user types `@`); support 2-char handles (`@[a-zA-Z0-9_]{2,64}`, e.g. `@ai`) everywhere.
3. **URL Auto-Linker Trailing Punctuation**: Strip trailing `. , ; : ! ? ، ؛ ) ]` from auto-linked URLs while preserving balanced parentheses like `https://en.wikipedia.org/wiki/Foo_(bar)`.
4. **401 Unauthorized / Account Switch State Leak**: On HTTP `401` or Logout, atomically cancel sync jobs, clear auth token, clear Room tables (`chats`, `messages`, `drafts`), reset sync cursors & mention maps, and clear backstack to Auth.
5. **Channel & Restricted Group Member-List Privacy (`v3.4.2` Parity)**: Respect `can_view_members`, `can_add_members`, and `members_hidden` (hide Members tab & Add FAB for channel subscribers & restricted group members).
6. **`@support` Official Bot & Saved Messages Guards**: `@support` stays strictly read-only (composer hidden, blue official badge + security notice); Saved Messages always renders the official blue tick & ring.
7. **Sync Thread Hygiene & Lifecycle**: Run `/sync` strictly on `Dispatchers.IO`, keep it single-flight, pause in `Lifecycle.State.STOPPED`, and resume on `ON_START`.

---

## 7. Final Verification Checklist (Must Pass Before Finishing)

- [ ] **Build**: `./gradlew assembleDebug` compiles with 0 errors.
- [ ] **Channel Preview Join & Error UX**:
  - Opening a public channel preview (`GET /chats/{id}/preview`) fires ZERO `/read` or `/typing` calls.
  - Tapping **`عضویت در کانال`** shows button spinner, joins cleanly without any red error banner, transitions smoothly in-place to member view, and raw `/home/...` or SQL strings can NEVER appear in UI banners.
- [ ] **Hashtags & File Cards (Screenshot Bugs)**:
  - `#شیطان_آسمانی_برج_را_به_خاک_و_خون_می‌کشد` renders as ONE complete blue clickable hashtag (NOT cut at `می|کشد`).
  - `#The_Heavenly_Demon_Wrecks_the_Tower` renders with `#` on the LEFT (NOT `...#`).
  - File attachments display real filename (or clean `فایل پیوست (...)` instead of bare `file`), extension badge (`PDF`/`ZIP`/etc.), and formatted size when available.
- [ ] **Group Reply & `@username` Tagging**:
  - Reply or `@username` mention in a group shows blue `@` badge on chat list (even if muted), `@` notification text, floating `@` jump FAB + blue edge highlight in group, and clears cleanly via `POST /chats/{id}/mentions/read` (`{ "message_id": ... }`).
- [ ] **Live Ads In-App Deep-Linking**:
  - `@dhkugh` ad (`target_kind = "mention"`) opens IN-APP via `GET /resolve/dhkugh` (ZERO external browser!).
  - Private invite ad (`#join=CODE`, `target_kind = "invite"`) opens IN-APP preview via `GET /chats/invite/{code}` with explicit Join button (`POST /chats/invite/{code}`).
  - External URL ad opens Custom Tabs / external browser cleanly.
- [ ] **Zero-Lag Keyboard & IME↔Emoji Swap**:
  - `windowSoftInputMode="adjustNothing"` + `UnifiedInputTray` (no root `.imePadding()`).
  - Opening keyboard in a 50+ message group causes 0 bubble recompositions.
  - Tapping **Emoji while Keyboard is open** swaps with **0.0 px jump/bounce** and zero lag.
  - Tapping **Keyboard while Emoji is open** swaps back with **0.0 px jump/bounce**.
  - Hardware Back dismisses Emoji panel before leaving chat.
