# پرامپت جامع آپدیت اپلیکیشن اندروید کاردینال — نسخه `v4.4.0` (`versionCode = 440`)
## ویژگی‌های جدید: **اشتراک تیک قرمز (Red Badge)** + **بخش اختصاصی «خانه» (مرکز کامل انیمه — مرور، جست‌وجو، پخش آنلاین ExoPlayer/WebView و دانلود مستقیم)**

> **مخزن هدف:** `https://github.com/mhmdrdapaydar324-bit/apk` (مبتنی بر commit `f87db6b` — `v4.2.0` یا نسخه پس از اعمال `v4.3.0`)
> **بک‌اند هماهنگ‌شده:** کاردینال سرور `v3.10.0` روی `https://best-zone.ir/messenger/api/v1/` (همه Endpointها، فیلدهای تیک قرمز و اسکریپر چندسایته از قبل روی سرور پیاده‌سازی و آماده شده‌اند)
> **پکیج پایه پروژه:** `com.example` (`applicationId = "com.aistudio.cardinal.mrxvkp"`)

---

## قوانین طلایی اجرا (حتماً رعایت شود)
1. **عدم شکستن کدهای موجود:** هیچ قابلیت فعلی (چت، تماس P2P، پوشه‌ها، گیف‌های ذخیره‌شده، پخش‌کننده ویدیو، دانلودر، تم‌ها، بهینه‌سازی Low-RAM، گالری پیوست) نباید آسیب ببیند.
2. **سازگاری کامل با قرارداد سرور `v3.10.0`:** تمام نام‌های JSON، مسیرهای Retrofit و کدهای خطای ذکرشده در این پرامپت دقیقاً مطابق با `api/v1/controllers/AnimeController.php`، `core/Helpers.php` و `core/AnimeScraper.php` سرور هستند — نام هیچ کلید JSON را تغییر ندهید.
3. **پشتیبانی گوشی‌های ضعیف (Low-RAM Friendly):**
   - آیکون تیک قرمز مثل تیک آبی و زرد با `LruCache<Long, ImageBitmap>` کش شود (بدون رندر مکرر Canvas در هر فریم).
   - پوسترهای گرید انیمه در Coil با `size(320, 480)` و `crossfade(120)` (و بدون crossfade در حالت Low-RAM) بارگذاری شوند.
   - `ExoPlayer` فقط وقتی کاربر روی دکمه پخش کلیک کرد ساخته شود و داخل `DisposableEffect` بلافاصله `release()` شود.
4. **به‌روزرسانی نسخه در `app/build.gradle.kts`:**
   - `versionCode = 440`
   - `versionName = "4.4.0"`
   - افزودن وابستگی HLS برای ExoPlayer (جهت پخش لینک‌های `.m3u8` سایت‌های انیمه):
     ```kotlin
     implementation("androidx.media3:media3-exoplayer-hls:1.5.1")
     ```

---

## بخش ۱: پشتیبانی کامل از «تیک قرمز» (Red Badge Subscription) در کل اپلیکیشن

### ۱.۱. قرارداد JSON سرور (`v3.10.0`)
سرور در تمام پاسخ‌های کاربر/پروفایل/پیام/چت خصوصی/تماس/Sync فیلدهای زیر را برمی‌گرداند:
- `is_premium_red: Boolean` (در پاسخ‌های قدیمی‌تر ممکن است نباشد → پیش‌فرض `false`)
- `red_badge_expires_at: String?` (تاریخ انقضا به فرمت ISO-8601 یا `null`)
- `red_badge_remaining_seconds: Long` (ثانیه‌های باقیمانده، پیش‌فرض `0L`)
- `can_access_anime_home: Boolean` (پیش‌فرض `false`، برابر با فعال بودن تیک قرمز)

> **نکته بسیار مهم:** تیک قرمز **فقط برای کاربران (اکانت‌های شخصی)** است و روی گروه‌ها و کانال‌ها (نوع `group` و `channel`) و روی چت `saved` و `@support` نمایش داده **نمی‌شود**.
> در گفت‌وگوی خصوصی (`chat.type == "private"`), هم `chat` و هم `chat.peer` دارای `is_premium_red` و `red_badge_expires_at` هستند.

### ۱.۲. آپدیت مدل‌ها در `app/src/main/java/com/example/data/model/ApiModels.kt`
فیلدهای تیک قرمز را با مقدار پیش‌فرض ایمن به تمام DTOهای زیر اضافه کنید:
1. **`UserDto`** (و `UserSummaryDto` / `ChatPeerDto` / `MemberDto` / `ContactDto` / `ReactionUserDto` / `ReadReceiptUserDto` / `PollVoterDto` — هر DTO کاربری که `is_premium_yellow` دارد):
   ```kotlin
   @Json(name = "is_premium_red") val isPremiumRed: Boolean = false,
   @Json(name = "red_badge_expires_at") val redBadgeExpiresAt: String? = null,
   @Json(name = "red_badge_remaining_seconds") val redBadgeRemainingSeconds: Long = 0L,
   @Json(name = "can_access_anime_home") val canAccessAnimeHome: Boolean = false,
   ```
2. **`ChatDto`** (برای نمایش تیک قرمز در ردیف لیست چت‌های خصوصی):
   ```kotlin
   @Json(name = "is_premium_red") val isPremiumRed: Boolean = false,
   @Json(name = "red_badge_expires_at") val redBadgeExpiresAt: String? = null,
   ```
3. **`MeBadgesDto` / `LiveUserBadgeDto` / `OnlineUserStatusDto` / `SyncUserPresenceDto`** (در پاسخ `GET sync` فیلدهای `me_badges`، `online_users` و `active_chat_sender_badges`):
   ```kotlin
   @Json(name = "is_premium_red") val isPremiumRed: Boolean? = null,
   @Json(name = "red_badge_expires_at") val redBadgeExpiresAt: String? = null,
   @Json(name = "red_badge_remaining_seconds") val redBadgeRemainingSeconds: Long? = null,
   @Json(name = "can_access_anime_home") val canAccessAnimeHome: Boolean? = null,
   ```

### ۱.۳. توابع کمکی تاریخ انقضا در `app/src/main/java/com/example/util/Formatters.kt`
درست کنار `isYellowBadgeActive(...)` اضافه کنید:
```kotlin
fun isRedBadgeActive(isPremiumRed: Boolean, expiresAtIso: String?): Boolean {
  if (!isPremiumRed) return false
  if (expiresAtIso.isNullOrBlank()) return true
  val expMs = parseIsoToMillis(expiresAtIso) ?: return true
  return expMs > System.currentTimeMillis()
}
```
و Extensionهای کمکی روی `UserDto` و `ChatDto`:
```kotlin
fun UserDto.hasActiveRedBadge(): Boolean =
  Formatters.isRedBadgeActive(isPremiumRed || canAccessAnimeHome, redBadgeExpiresAt)

fun ChatDto.hasActivePeerRedBadge(): Boolean =
  type == "private" && !isSavedChat() && !isSupportBotChat() &&
    Formatters.isRedBadgeActive(
      isPremiumRed || (peer?.isPremiumRed == true),
      redBadgeExpiresAt ?: peer?.redBadgeExpiresAt,
    )
```

### ۱.۴. همگام‌سازی لایو (Real-time Sync) در `MainViewModel.kt` و `ChatViewModel.kt`
در هر نقطه‌ای که `isPremiumYellow` و `yellowBadgeExpiresAt` از `sync` (`me_badges`, `online_users`, `active_chat_sender_badges`) مرج و ذخیره می‌شود (خطوط ~634، 643، 649، 702، 737، 793، 817 در `MainViewModel.kt` و ~208 در `ChatViewModel.kt`):
- دقیقاً به همان شکل `isPremiumRed`، `redBadgeExpiresAt` و `canAccessAnimeHome` را نیز مرج و به `currentUser`، `meBadges`، `liveUserBadges` و لیست چت‌ها منتقل کنید.
- به این ترتیب به محض اینکه ادمین اصلی در پنل مدیریت تیک قرمز را برای کاربری فعال یا لغو کند، بدون نیاز به خروج/ورود مجدد، هم تیک قرمز کنار نامش ظاهر/حذف می‌شود و هم دسترسی به بخش «خانه» بی‌درنگ به‌روز می‌شود!

### ۱.۵. رندر سه‌بعدی و کش‌شده‌ی تیک قرمز در `app/src/main/java/com/example/ui/components/CardinalComponents.kt`
1. رنگ‌های تیک قرمز را در `ui/theme/Color.kt` تعریف کنید:
   ```kotlin
   val PremiumRedStart = Color(0xFFFF4D6D)
   val PremiumRedMid = Color(0xFFE11D48)
   val PremiumRedEnd = Color(0xFF9F1239)
   ```
2. در `CardinalComponents.kt`، تابع `renderVerifiedBadgeBitmap` را به جای `isPremium: Boolean` به `enum class CardinalBadgeKind { BLUE, YELLOW, RED }` ارتقا دهید (کلید `LruCache`: `(kind.ordinal.toLong() shl 32) or px.toLong()`):
   - برای `CardinalBadgeKind.RED`: همان مسیر ستاره ۱۶-رأس کاردینال با گرادینت ۳-رنگ (`PremiumRedStart -> PremiumRedMid -> PremiumRedEnd`) + تیک سفید با Stroke گرد و شفاف!
3. Composable جدید `PremiumRedBadge(size: Dp = 16.dp)` را بسازید.
4. امضای `VerifiedBadgesRow` را با **پیش‌فرض ایمن** توسعه دهید:
   ```kotlin
   @Composable
   fun VerifiedBadgesRow(
     isVerifiedBlue: Boolean,
     isPremiumYellow: Boolean,
     modifier: Modifier = Modifier,
     badgeSize: Dp = 16.dp,
     isPremiumRed: Boolean = false,
   ) {
     if (!isVerifiedBlue && !isPremiumYellow && !isPremiumRed) return
     Row(
       modifier = modifier,
       horizontalArrangement = Arrangement.spacedBy(3.dp),
       verticalAlignment = Alignment.CenterVertically,
     ) {
       if (isVerifiedBlue) OfficialBlueBadge(size = badgeSize)
       if (isPremiumYellow) PremiumYellowBadge(size = badgeSize)
       if (isPremiumRed) PremiumRedBadge(size = badgeSize)
     }
   }
   ```
5. **`isPremiumRed` را به همه نقاط نمایش نام کاربر پاس دهید:**
   - `HomeScreen.kt`: هدر منوی کشویی (پروفایل خود کاربر)، ردیف چت‌های خصوصی (فقط `chat.type == "private"` و نه گروه/کانال/ذخیره‌شده/پشتیبانی)، و نتایج جست‌وجوی جهانی کاربر.
   - `ChatDetailScreen.kt`: هدر چت خصوصی، نام فرستنده روی حباب‌های پیام در گروه، لیست رأی‌دهندگان نظرسنجی، لیست واکنش‌ها و پیام‌های خوانده‌شده (`CardinalV34Components.kt`).
   - `ChatInfoScreen.kt`: پروفایل کاربر (به همراه کارت وضعیت اشتراک تیک قرمز مشابه کارت تیک زرد، با نمایش روزهای باقی‌مانده!) و لیست اعضای گروه.
   - `ProfileAndSettingsScreen.kt`: پروفایل خود کاربر + کارت زیبای «اشتراک تیک قرمز کاردینال» با نمایش روزهای باقی‌مانده و دکمه میانبر «ورود به بخش خانه»!
   - `SearchAndDiscoverScreen.kt`, `ContactsScreen.kt`, `ChatPeekPreviewDialog.kt`, و `MainActivity.kt` (کارت‌های پروفایل/دیالوگ‌های پیش‌نمایش).

---

## بخش ۲: قرارداد کامل API بخش «خانه» (انیمه) در سرور `v3.10.0`

همه Endpointها زیر `CardinalConstants.BASE_URL` (`https://best-zone.ir/messenger/api/v1/`) هستند و به‌صورت خودکار هدر `Authorization: Bearer {token}` را از `NetworkModule` دریافت می‌کنند.
در صورت نداشتن تیک قرمز فعال، تمامی Endpointها (به جز `anime/access`) کد HTTP **`403`** با `error_code = "RED_BADGE_REQUIRED"` برمی‌گردانند.

### ۲.۱. لیست دقیق Endpointها برای `CardinalApiService.kt`
```kotlin
// 5.10 «خانه» Anime Hub (Red Badge Subscription Exclusive — Server v3.10.0)
@GET("anime/access")
suspend fun getAnimeAccess(): Response<ApiEnvelope<AnimeAccessDto>>

@GET("anime/sites")
suspend fun getAnimeSites(): Response<ApiEnvelope<AnimeSitesResponseDto>>

@GET("anime/list")
suspend fun getAnimeList(
  @Query("site") siteKey: String,
  @Query("page") page: Int = 1,
  @Query("refresh") refresh: Int = 0,
): Response<ApiEnvelope<AnimeListResponseDto>>

@GET("anime/search")
suspend fun searchAnime(
  @Query("q") query: String,
  @Query("site") siteKey: String = "all",
  @Query("page") page: Int = 1,
  @Query("refresh") refresh: Int = 0,
): Response<ApiEnvelope<AnimeSearchResponseDto>>

@GET("anime/detail")
suspend fun getAnimeDetail(
  @Query("site") siteKey: String,
  @Query("url") url: String,
  @Query("refresh") refresh: Int = 0,
): Response<ApiEnvelope<AnimeDetailDto>>

@GET("anime/bookmarks")
suspend fun getAnimeBookmarks(): Response<ApiEnvelope<AnimeBookmarksResponseDto>>

@POST("anime/bookmarks")
suspend fun toggleAnimeBookmark(
  @Body body: AnimeBookmarkToggleRequest,
): Response<ApiEnvelope<AnimeBookmarkToggleResponseDto>>

@DELETE("anime/bookmarks/{id}")
suspend fun deleteAnimeBookmark(
  @Path("id") bookmarkId: Long,
): Response<ApiEnvelope<GenericActionResponseDto>>
```

### ۲.۲. مدل‌های دقیق Moshi برای بخش خانه (`ApiModels.kt` یا فایل جدا `AnimeModels.kt`)
```kotlin
data class AnimeAccessDto(
  @Json(name = "has_access") val hasAccess: Boolean = false,
  @Json(name = "is_premium_red") val isPremiumRed: Boolean = false,
  @Json(name = "can_access_anime_home") val canAccessAnimeHome: Boolean = false,
  @Json(name = "red_badge_expires_at") val redBadgeExpiresAt: String? = null,
  @Json(name = "red_badge_remaining_seconds") val redBadgeRemainingSeconds: Long = 0L,
  @Json(name = "red_badge_remaining_days") val redBadgeRemainingDays: Int = 0,
  @Json(name = "enabled_sites_count") val enabledSitesCount: Int = 0,
  @Json(name = "support_username") val supportUsername: String = "support",
  @Json(name = "lock_message") val lockMessage: String? = null,
)

data class AnimeSiteDto(
  @Json(name = "site_key") val siteKey: String = "",
  @Json(name = "name") val name: String = "",
  @Json(name = "icon_emoji") val iconEmoji: String = "🎬",
  @Json(name = "accent_color") val accentColor: String = "#EF4444",
  @Json(name = "description") val description: String? = null,
  @Json(name = "sort_order") val sortOrder: Int = 0,
)

data class AnimeSitesResponseDto(
  @Json(name = "sites") val sites: List<AnimeSiteDto> = emptyList(),
  @Json(name = "count") val count: Int = 0,
  @Json(name = "red_badge_expires_at") val redBadgeExpiresAt: String? = null,
  @Json(name = "red_badge_remaining_seconds") val redBadgeRemainingSeconds: Long = 0L,
  @Json(name = "red_badge_remaining_days") val redBadgeRemainingDays: Int = 0,
)

data class AnimeItemDto(
  @Json(name = "site_key") val siteKey: String = "",
  @Json(name = "site_name") val siteName: String = "",
  @Json(name = "url") val url: String = "",
  @Json(name = "title") val title: String = "",
  @Json(name = "poster") val poster: String? = null,
  @Json(name = "poster_proxy") val posterProxy: String? = null,
  @Json(name = "year") val year: String? = null,
  @Json(name = "rating") val rating: String? = null,
  @Json(name = "genres") val genres: List<String> = emptyList(),
  @Json(name = "badges") val badges: List<String> = emptyList(),
  @Json(name = "excerpt") val excerpt: String? = null,
  @Json(name = "is_bookmarked") val isBookmarked: Boolean = false,
)

data class AnimeListResponseDto(
  @Json(name = "ok") val ok: Boolean = true,
  @Json(name = "site_key") val siteKey: String = "",
  @Json(name = "site_name") val siteName: String = "",
  @Json(name = "page") val page: Int = 1,
  @Json(name = "has_next") val hasNext: Boolean = false,
  @Json(name = "last_page") val lastPage: Int? = null,
  @Json(name = "items") val items: List<AnimeItemDto> = emptyList(),
  @Json(name = "cached") val cached: Boolean = false,
  @Json(name = "error") val error: String? = null,
)

data class AnimeSiteSearchStatDto(
  @Json(name = "site_key") val siteKey: String = "",
  @Json(name = "site_name") val siteName: String = "",
  @Json(name = "ok") val ok: Boolean = false,
  @Json(name = "count") val count: Int = 0,
  @Json(name = "error") val error: String? = null,
)

data class AnimeSearchResponseDto(
  @Json(name = "ok") val ok: Boolean = true,
  @Json(name = "query") val query: String = "",
  @Json(name = "page") val page: Int = 1,
  @Json(name = "has_next") val hasNext: Boolean = false,
  @Json(name = "items") val items: List<AnimeItemDto> = emptyList(),
  @Json(name = "site_stats") val siteStats: List<AnimeSiteSearchStatDto> = emptyList(),
  @Json(name = "cached") val cached: Boolean = false,
)

data class AnimeMediaLinkDto(
  @Json(name = "url") val url: String = "",
  @Json(name = "label") val label: String = "",
  @Json(name = "type") val type: String = "download", // "download" | "video" | "hls" | "iframe" | "subtitle" | "watch_page"
  @Json(name = "ext") val ext: String? = null,
  @Json(name = "quality") val quality: String? = null,
  @Json(name = "season") val season: String? = null,
  @Json(name = "episode") val episode: String? = null,
  @Json(name = "sub_type") val subType: String? = null,
  @Json(name = "size_hint") val sizeHint: String? = null,
)

data class AnimeDetailDto(
  @Json(name = "ok") val ok: Boolean = true,
  @Json(name = "site_key") val siteKey: String = "",
  @Json(name = "site_name") val siteName: String = "",
  @Json(name = "site_emoji") val siteEmoji: String? = null,
  @Json(name = "url") val url: String = "",
  @Json(name = "title") val title: String = "",
  @Json(name = "alt_title") val altTitle: String? = null,
  @Json(name = "poster") val poster: String? = null,
  @Json(name = "poster_proxy") val posterProxy: String? = null,
  @Json(name = "synopsis") val synopsis: String? = null,
  @Json(name = "year") val year: String? = null,
  @Json(name = "rating") val rating: String? = null,
  @Json(name = "studio") val studio: String? = null,
  @Json(name = "status_text") val statusText: String? = null,
  @Json(name = "genres") val genres: List<String> = emptyList(),
  @Json(name = "badges") val badges: List<String> = emptyList(),
  @Json(name = "streams") val streams: List<AnimeMediaLinkDto> = emptyList(),
  @Json(name = "downloads") val downloads: List<AnimeMediaLinkDto> = emptyList(),
  @Json(name = "subtitles") val subtitles: List<AnimeMediaLinkDto> = emptyList(),
  @Json(name = "related") val related: List<AnimeItemDto> = emptyList(),
  @Json(name = "is_bookmarked") val isBookmarked: Boolean = false,
  @Json(name = "cached") val cached: Boolean = false,
)

data class AnimeBookmarkDto(
  @Json(name = "id") val id: Long = 0L,
  @Json(name = "site_key") val siteKey: String = "",
  @Json(name = "site_name") val siteName: String = "",
  @Json(name = "url") val url: String = "",
  @Json(name = "title") val title: String = "",
  @Json(name = "poster") val poster: String? = null,
  @Json(name = "poster_proxy") val posterProxy: String? = null,
  @Json(name = "meta_text") val metaText: String? = null,
  @Json(name = "is_bookmarked") val isBookmarked: Boolean = true,
  @Json(name = "created_at") val createdAt: String? = null,
)

data class AnimeBookmarksResponseDto(
  @Json(name = "bookmarks") val bookmarks: List<AnimeBookmarkDto> = emptyList(),
  @Json(name = "count") val count: Int = 0,
)

data class AnimeBookmarkToggleRequest(
  @Json(name = "site_key") val siteKey: String,
  @Json(name = "url") val url: String,
  @Json(name = "title") val title: String,
  @Json(name = "poster") val poster: String? = null,
  @Json(name = "meta_text") val metaText: String? = null,
)

data class AnimeBookmarkToggleResponseDto(
  @Json(name = "bookmarked") val bookmarked: Boolean = false,
  @Json(name = "id") val id: Long? = null,
  @Json(name = "removed_id") val removedId: Long? = null,
)
```

### ۲.۳. بارگذاری ایمن پوسترها از پراکسی سرور (`/anime/poster`)
سرور در هر آیتم و جزئیات، فیلد `poster_proxy` به شکل مسیر نسبی (مثلاً `anime/poster?site=animster&u=...` یا `/anime/poster?...`) برمی‌گرداند. یک تابع کمکی بسازید:
```kotlin
fun resolveAnimePosterUrl(siteKey: String, posterProxy: String?, rawPoster: String?, token: String?): String? {
  if (!posterProxy.isNullOrBlank()) {
    val clean = posterProxy.trimStart('/')
    val base = CardinalConstants.BASE_URL.trimEnd('/')
    val full = if (clean.startsWith("http")) clean else "$base/$clean"
    return if (!token.isNullOrBlank() && !full.contains("token=")) {
      val sep = if (full.contains("?")) "&" else "?"
      "$full${sep}token=${java.net.URLEncoder.encode(token, "UTF-8")}"
    } else full
  }
  if (!rawPoster.isNullOrBlank() && siteKey.isNotBlank()) {
    val base = CardinalConstants.BASE_URL.trimEnd('/')
    val encodedU = java.net.URLEncoder.encode(rawPoster, "UTF-8")
    val tokPart = if (!token.isNullOrBlank()) "&token=${java.net.URLEncoder.encode(token, "UTF-8")}" else ""
    return "$base/anime/poster?site=${java.net.URLEncoder.encode(siteKey, "UTF-8")}&u=$encodedU$tokPart"
  }
  return rawPoster
}
```
> با این کار هم از طریق `Authorization: Bearer` (اگر ImageLoader از OkHttpClient احرازشده استفاده کند) و هم از طریق `token=...` (اگر ImageLoader ساده باشد) پوسترها با Referer صحیح و بدون محدودیت Hotlink، با کش سرور باز می‌شوند!

---

## بخش ۳: نقاط ورود در UI اصلی کاردینال (`HomeScreen.kt` + `MainActivity.kt`)

### ۳.۱. دکمه‌ی سریع «خانه» کنار آیکون جست‌وجو در نوار بالای `HomeScreen.kt`
در `HomeScreen.kt` (ردیف TopAppBar حوالی خطوط `745–770`، دقیقاً کنار `home_manage_tabs_button` و `home_search_button`):
- یک `IconButton` جدید با `modifier = Modifier.testTag("home_anime_hub_button")` اضافه کنید:
  - آیکون: `Icons.Rounded.Home` با رنگ برجسته قرمز شیک (`Color(0xFFF43F5E)` یا `PremiumRedStart`)
  - اگر کاربر تیک قرمز فعال دارد (`meHasRedBadge == true`)، یک نقطه کوچک سبز/قرمز (`6.dp`) گوشه آیکون نمایش دهید.
  - کلیک روی آن کال‌بک `onOpenAnimeHome()` را اجرا کند.

### ۳.۲. آیتم **«خانه»** در منوی کشویی (Drawer) داخل `HomeScreen.kt`
در بالای لیست `DrawerActionItem`های منوی کشویی (اولین آیتم منو، بالاتر از «پیام‌های ذخیره‌شده» و «مخاطبین»):
- یک `DrawerActionItem` اختصاصی برای **«خانه»** با آیکون `Icons.Rounded.Home` (رنگ `PremiumRedStart`) و یک برچسب کوچک سمت انتها:
  - اگر کاربر تیک قرمز فعال دارد: چیپ سبز **«فعال»**
  - اگر ندارد: چیپ قرمز ملایم **«تیک قرمز»**
- کلیک روی آن منو را ببندد و `onOpenAnimeHome()` را اجرا کند.

### ۳.۳. مسیر ناوبری در `MainActivity.kt`
- به `HomeScreen(...)` پارامتر `onOpenAnimeHome = { navController.navigate("anime_home") { launchSingleTop = true } }` اضافه کنید.
- در `NavHost` مسیرهای زیر را ثبت کنید:
  1. `composable("anime_home")`: نمایش `AnimeHomeScreen(...)` با `AnimeHubViewModel`.
  2. (اختیاری یا یکپارچه درون `AnimeHomeScreen` با State/BackHandler): نمای تمام‌صفحه‌ی جزئیات انیمه `AnimeDetailView` و پخش‌کننده ویدیوی تمام‌صفحه `AnimeVideoPlayerDialog` — حتماً از `BackHandler` استفاده کنید تا دکمه بازگشت اندروید ابتدا پلیر، سپس جزئیات، و سپس صفحه خانه را ببندد!

---

## بخش ۴: معماری کامل صفحه «خانه» (`AnimeHubViewModel.kt` + `AnimeHomeScreen.kt`)

### ۴.۱. `AnimeHubViewModel.kt` (`ui/viewmodel/AnimeHubViewModel.kt`)
مدیریت کامل State با `StateFlow<AnimeHubUiState>`:
- `isCheckingAccess: Boolean`
- `hasAccess: Boolean`
- `remainingDays: Int`, `expiresAt: String?`, `lockMessage: String?`
- `activeTab: AnimeHubTab` (`BROWSE` | `BOOKMARKS`)
- `sites: List<AnimeSiteDto>`
- `selectedSiteKey: String`
- `items: List<AnimeItemDto>`
- `currentPage: Int`, `hasNextPage: Boolean`, `isLoadingItems: Boolean`, `isLoadingMore: Boolean`, `errorMessage: String?`
- `searchQuery: String`, `isSearchMode: Boolean`, `searchAllSites: Boolean` (`false` = سایت فعلی، `true` = همه سایت‌های فعال همزمان)
- `bookmarks: List<AnimeBookmarkDto>`, `bookmarkedUrls: Set<String>`
- `selectedDetail: AnimeDetailDto?`, `isLoadingDetail: Boolean`, `detailError: String?`, `selectedQualityFilter: String` (`"all"` یا کیفیت خاص مثل `"1080p"`)
- `activePlayerStream: AnimeMediaLinkDto?` (برای باز کردن پخش‌کننده ExoPlayer یا WebView)

**منطق‌های کلیدی ViewModel:**
1. **`boot()`**: ابتدا `getAnimeAccess()` را صدا می‌زند.
   - اگر `hasAccess == false` → `hasAccess = false` (نمایش صفحه قفل تیک قرمز).
   - اگر `hasAccess == true` → به صورت موازی `getAnimeSites()` و `getAnimeBookmarks()` را صدا می‌زند، اولین سایت فعال را انتخاب و `loadPage(siteKey, page = 1)` را اجرا می‌کند.
2. **مدیریت خطای `403 RED_BADGE_REQUIRED`**: در هر یک از متدهای `loadPage`، `search`، `openDetail`، `toggleBookmark` اگر سرور 403 با کد `RED_BADGE_REQUIRED` داد، بلافاصله `hasAccess = false` شود تا کاربر صفحه قفل را ببیند.
3. **صفحه‌بندی (Infinite Scroll / دکمه بارگذاری بیشتر)**: در حالت `BROWSE` وقتی `hasNextPage == true` است، کاربر با رسیدن به انتهای گرید یا زدن دکمه «صفحه بعد» صفحه `currentPage + 1` را می‌گیرد و به انتهای `items` اضافه می‌کند (بدون تکرار بر اساس `url`).
4. **جست‌وجو**:
   - با وارد کردن حداقل ۲ کاراکتر و زدن Search (کیبورد `ImeAction.Search` یا دکمه جست‌وجو)، `searchAnime(query, siteKey = if (searchAllSites) "all" else selectedSiteKey)` فراخوانی می‌شود.
   - در حالت `searchAllSites = true`، نتایج تجمیعی از همه سایت‌های فعال با برچسب نام سایت روی هر کارت نمایش داده می‌شوند.
5. **علاقه‌مندی‌ها (Optimistic UI)**: کلیک روی آیکون قلب روی کارت یا صفحه جزئیات فوراً آیکون را آپدیت می‌کند، `POST anime/bookmarks` را می‌زند و در صورت خطا rollback می‌کند.

### ۴.۲. طراحی UI صفحه «خانه» (`ui/screens/AnimeHomeScreen.kt`)
تمامی رابط کاربری به زبان **فارسی روان (RTL)** و کاملاً هماهنگ با تم شب/روز `LocalCardinalColors.current`:

1. **نوار بالا (TopBar):**
   - دکمه بازگشت به چت‌ها
   - آیکون قرمز خانه + عنوان **«خانه»** + زیرعنوان روزهای باقیمانده اشتراک (مثلاً `اشتراک تیک قرمز • ۲۵ روز باقی‌مانده`)
   - دکمه تازه‌سازی (Refresh با `refresh = 1`)
2. **حالت قفل (نداشتن تیک قرمز):**
   - کارت مرکزی بسیار شیک با `PremiumRedBadge(size = 56.dp)`
   - تیتر: **«بخش خانه ویژه اشتراک تیک قرمز کاردینال»**
   - فهرست امکانات (مرور همه سایت‌های انیمه فعال، جست‌وجوی یکپارچه، پخش آنلاین با پلیر داخلی و دانلود مستقیم با تفکیک کیفیت، ذخیره لیست علاقه‌مندی‌ها)
   - دکمه‌ی اصلی قرمز: **«بررسی مجدد وضعیت اشتراک»** (فراخوانی `boot()`)
   - متن راهنما: *«برای تهیه یا تمدید اشتراک تیک قرمز با مدیریت کاردینال در تماس باشید.»*
3. **حالت باز (دارندگان تیک قرمز):**
   - **تب‌های بالا:** دو تب شیک **«مرور سایت‌ها»** و **«علاقه‌مندی‌ها (تعداد)»**.
   - **نوار جست‌وجو:** فیلد جست‌وجو (پشتیبانی فارسی و انگلیسی) + چیپ سوییچ سریع **`سایت فعلی` / `همه سایت‌ها`** + دکمه پاک کردن جست‌وجو.
   - **نوار چیپ‌های سایت‌ها (`LazyRow`):** نمایش تمام سایت‌های فعال برگردانده‌شده توسط `GET anime/sites` (با `icon_emoji` و `name`؛ چیپ فعال با پس‌زمینه گرادینت قرمز).
     - *نکته مهم:* لیست سایت‌ها به‌هیچ‌وجه در اپ هاردکد نشود؛ ۱۰۰٪ داینامیک از سرور خوانده شود تا هر تغییر ادمین در پنل مدیریت (تغییر دامنه، خاموش/روشن کردن سایت، افزودن سایت جدید) بی‌درنگ در اپ منعکس شود!
   - **گرید پوستری (`LazyVerticalGrid`, `GridCells.Adaptive(minSize = 135.dp)` یا ۲/۳ ستونه):**
     - پوستر با نسبت `2f / 3f` (`ContentScale.Crop`) + fallback شیک با عنوان انیمه در صورت نبود پوستر
     - بج امتیاز بالای کارت (`★ 8.7`)، تگ نام سایت پایین کارت، و دکمه قلب علاقه‌مندی گوشه بالای کارت
     - عنوان ۲ خطی (`maxLines = 2`, `TextOverflow.Ellipsis`) + سال و برچسب‌ها (`دوبله` / `زیرنویس`)
     - در انتهای لیست: دکمه یا لودر خودکار «مشاهده انیمه‌های بیشتر» هنگام `hasNextPage == true`
     - حالت خطا/خالی: پیام فارسی واضح با دکمه «تلاش مجدد» یا «انتخاب سایت دیگر».

### ۴.۳. صفحه جزئیات انیمه + پخش آنلاین (ExoPlayer & WebView) + دانلود مستقیم (`CardinalDownloadManager`)
با لمس هر کارت انیمه، نمای جزئیات (`AnimeDetailScreen` / Overlay تمام‌صفحه) باز می‌شود:
1. **هدر سینمایی (Hero):**
   - پس‌زمینه بلور یا گرادینت تیره از پوستر + پوستر واضح در کنار عنوان اصلی و `altTitle`
   - چیپ‌های اطلاعات (`siteName`, `year`, `★ rating`, `studio`, `statusText`, `badges`, `genres`)
   - دکمه‌های سریع: **«علاقه‌مندی ♥/♡»** و **«تازه‌سازی لینک‌ها ↻»**
   - باکس **خلاصه داستان** (قابل باز/بسته شدن اگر طولانی بود)
2. **بخش پخش آنلاین (`detail.streams`):**
   - هر لینک پخش دارای دکمه **«پخش در کاردینال»**:
     - اگر `type == "video"` یا `type == "hls"` یا پسوند `mp4`/`webm`/`m3u8` بود → باز کردن **پخش‌کننده بومی تمام‌صفحه ExoPlayer** (`AnimeVideoPlayerDialog`) با:
       - `ExoPlayer.Builder(context)` + پشتیبانی همزمان MP4 و **HLS (`HlsMediaSource` / `DefaultMediaSourceFactory` با `media3-exoplayer-hls`)**
       - کنترل‌های کامل (Play/Pause، جلو/عقب ۱۰ ثانیه، نوار زمان، تغییر سرعت پخش `1x/1.25x/1.5x/2x`، دکمه چرخش افقی تمام‌صفحه Landscape، دکمه باز کردن در پلیر خارجی مثل MX Player / VLC با `Intent.ACTION_VIEW` در صورت نیاز!)
       - مدیریت خطای پلیر با پیام فارسی + دکمه جایگزین «باز کردن در مرورگر داخلی / پلیر خارجی»
     - اگر `type == "iframe"` یا `type == "watch_page"` بود → باز کردن مستقیم درون **`CardinalMediaWebViewDialog`** (پلیر وب ایمن موجود در پروژه با پشتیبانی تمام‌صفحه ویدیو!)
3. **بخش لینک‌های دانلود (`detail.downloads`):**
   - **چیپ‌های فیلتر کیفیت** در بالای بخش (`همه`, `1080p`, `720p`, `480p`, ...) ساخته شده به‌صورت داینامیک از کیفیت‌های موجود در `detail.downloads`.
   - هر ردیف لینک شامل:
     - عنوان (`label`) + تگ‌های رنگی (`season`, `episode`, `quality`, `subType`, `ext`, `sizeHint`)
     - **دکمه «دانلود»:** متصل مستقیم به **`CardinalDownloadManager.download(...)`** (دسته `DownloadCategory.VIDEO` یا `DownloadCategory.DOCUMENT`) با نمایش نوار درصد پیشرفت زنده روی همان ردیف، دکمه لغو، و پس از تکمیل نمایش دکمه‌های **«پخش فایل دانلودشده»** و **«ذخیره در گالری/دانلودهای گوشی»** (`exportToPublicDeviceStorage`)!
     - **دکمه «پخش»** (برای لینک‌های `.mp4`، `.webm`، `.m3u8` و حتی `.mkv` با fallback به پلیر خارجی): باز کردن مستقیم در ExoPlayer داخلی بدون نیاز به دانلود کامل!
     - **دکمه «کپی لینک»**: کپی در Clipboard + نمایش Toast/Snackbar «لینک دانلود کپی شد».
   - اگر `downloads` خالی بود: نمایش توضیح راهنما + دکمه «باز کردن صفحه در مرورگر داخلی» (`CardinalMediaWebViewDialog`).
4. **بخش زیرنویس‌ها (`detail.subtitles`):** دانلود مستقیم فایل `.srt`/`.ass`/`.zip` با `CardinalDownloadManager`.
5. **بخش انیمه‌های مشابه (`detail.related`):** `LazyRow` کارت‌های پوستری که با کلیک هرکدام مستقیم جزئیات همان انیمه باز می‌شود.

---

## بخش ۵: چک‌لیست تست و تأیید نهایی پیش از Commit
پیش از نهایی کردن بیلد (`./gradlew assembleDebug` یا `assembleRelease`) تمام موارد زیر را تأیید کنید:
1. `./gradlew :app:compileDebugKotlin` بدون هیچ خطای کامپایل یا unresolved reference عبور کند.
2. **تست تیک قرمز:**
   - کاربری که در پنل ادمین سرور تیک قرمز دارد، کنار نامش در لیست چت‌های خصوصی، هدر چت، پیام‌های گروه، پروفایل، مخاطبین و منوی کشویی تیک سه‌بعدی قرمز نمایش داده شود.
   - روی گروه‌ها و کانال‌ها تیک قرمز نمایش داده **نشود**.
   - با فعال/لغو کردن تیک قرمز از پنل ادمین، در سیکل بعدی `sync` (چند ثانیه) وضعیت کاربر در اپ به‌روز شود.
3. **تست بخش «خانه»:**
   - کاربر بدون تیک قرمز با زدن آیکون «خانه» کنار جست‌وجو یا آیتم «خانه» در منو، صفحه قفل شیک «ویژه اشتراک تیک قرمز» را ببیند و دکمه «بررسی مجدد» کار کند.
   - کاربر دارای تیک قرمز به تمام سایت‌های فعال (`GET anime/sites`) دسترسی داشته باشد؛ با خاموش کردن یک سایت از پنل ادمین، آن سایت از چیپ‌ها حذف شود.
   - مرور صفحه ۱ و ۲، جست‌وجوی تک‌سایت و همه‌سایت‌ها، نمایش پوسترها از پراکسی `/anime/poster`، افزودن/حذف علاقه‌مندی‌ها، باز کردن جزئیات، فیلتر کیفیت دانلود، دانلود فایل با `CardinalDownloadManager` و پخش ویدیوی مستقیم/HLS در ExoPlayer و `iframe` در `CardinalMediaWebViewDialog` همگی بدون کرش و روان اجرا شوند.
4. `versionCode = 440` و `versionName = "4.4.0"` در `app/build.gradle.kts` ثبت شده باشد.
