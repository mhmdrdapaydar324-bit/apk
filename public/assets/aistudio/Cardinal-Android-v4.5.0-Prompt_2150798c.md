# پرامپت جامع آپدیت اپلیکیشن اندروید کاردینال — نسخه `v4.5.0` (`versionCode = 450`)
## معماری **صفر٪ فشار روی هاست (100% On-Device Extraction)** + **تیک قرمز** + **بازطراحی سینمایی «خانه» با ۷ پارسر اختصاصی دقیق (و حذف کامل MovieToon)**

> **مخزن هدف:** `https://github.com/mhmdrdapaydar324-bit/apk` (مبتنی بر `v4.2.0` / `v4.3.0` / `v4.4.0`)
> **بک‌اند هماهنگ‌شده:** کاردینال سرور `v3.11.0` روی `https://best-zone.ir/messenger/api/v1/`
> **پکیج پایه پروژه:** `com.example` (`applicationId = "com.aistudio.cardinal.mrxvkp"`)

---

## اصل معماری غیرقابل‌تغییر: صفر٪ فشار روی هاست `best-zone.ir`!
> **تحت هیچ شرایطی اپلیکیشن اندروید نباید اندپوینت‌های `anime/list`، `anime/search`، `anime/detail` یا `anime/poster` را از سرور `best-zone.ir` صدا بزند!** (این اندپوینت‌ها روی سرور `v3.11.0` به‌صورت پیش‌فرض غیرفعال هستند تا CPU، RAM، دیسک و Entry Processes هاست به هیچ عنوان درگیر استخراج نشوند.)

**وظیفه سرور `best-zone.ir` برای اندروید فقط و فقط این ۳ مورد فوق‌سبک است:**
1. `GET anime/access` — بررسی اعتبار اشتراک تیک قرمز کاربر.
2. `GET anime/sites` — دریافت فهرست سایت‌های فعال تنظیم‌شده توسط ادمین (`site_key`, `name`, `base_url`, `list_path`, `page_pattern`, `search_pattern`, `accent_color`, `icon_emoji`).
3. `GET/POST/DELETE anime/bookmarks` — همگام‌سازی علاقه‌مندی‌های کاربر.

**کل استخراج لیست‌ها، ژانرها، جست‌وجوها، پوسترها، لینک‌های دانلود و پخش آنلاین ۱۰۰٪ مستقیم روی خود گوشی کاربر (با `OkHttpClient` مستقل و `Jsoup`) اجرا می‌شود!**
- مزیت مضاعف در اندروید: چون درخواست‌ها مستقیماً با **اینترنت و آی‌پی ایرانِ خود گوشی کاربر** ارسال می‌شوند، سایت‌های دارای محدودیت آی‌پی ایران مثل `hexdl.com`، `zardfilm.in`، `f2mtv.top` و `animex.ing` بدون نیاز به هیچ پراکسی و بدون ذره‌ای فشار روی هاست، به‌صورت بومی و با حداکثر سرعت باز می‌شوند!

---

## قوانین طلایی اجرا و وابستگی‌ها (`app/build.gradle.kts`)
1. **عدم شکستن کدهای موجود:** هیچ قابلیت فعلی (چت، تماس P2P، پوشه‌ها، گیف‌ها، ویدیو، دانلودر، تم‌ها، Low-RAM، گالری پیوست) آسیب نبیند.
2. **نسخه جدید در `app/build.gradle.kts`:**
   - `versionCode = 450`
   - `versionName = "4.5.0"`
3. **وابستگی‌های جدید در `dependencies { ... }`:**
   ```kotlin
   implementation("org.jsoup:jsoup:1.18.1")
   implementation("androidx.media3:media3-exoplayer-hls:1.5.1")
   ```
4. **حذف کامل `MovieToon`:** هیچ کجا در کد، سایت‌های پیش‌فرض یا فیلترها نباید `movietoon` نمایش داده شود (و اگر از سرور قدیمی هم رسید، در کلاینت فیلتر شود: `.filter { !it.siteKey.equals("movietoon", ignoreCase = true) }`).
5. **بهینه برای گوشی‌های Low-RAM:**
   - کش حافظه (`LruCache`) روی مدل‌های پارس‌شده (۴ دقیقه برای لیست/ژانر، ۱۰ دقیقه برای جزئیات).
   - بارگذاری پوسترها در Coil با `size(320, 480)` و `ImageRequest` همراه با هدر `Referer` سایت مبدا (برای پوسترهای AniList بدون نیاز به Referer).
   - ایجاد `ExoPlayer` فقط هنگام کلیک روی پخش و آزادسازی فوری داخل `DisposableEffect`.

---

## بخش ۱: اشتراک «تیک قرمز» (Red Badge) در سراسر اپ (اگر از v4.4.0 اعمال نشده)

### ۱.۱. فیلدهای JSON سرور (`v3.11.0`)
در `UserDto`، `ChatDto` و پاسخ‌های `sync` (`MeBadgesDto`, `LiveUserBadgeDto`):
```kotlin
@Json(name = "is_premium_red") val isPremiumRed: Boolean = false,
@Json(name = "red_badge_expires_at") val redBadgeExpiresAt: String? = null,
@Json(name = "red_badge_remaining_seconds") val redBadgeRemainingSeconds: Long = 0L,
@Json(name = "can_access_anime_home") val canAccessAnimeHome: Boolean = false,
```
- تیک قرمز فقط برای اکانت‌های شخصی (`type == "private"`) نمایش داده می‌شود (نه گروه/کانال/Saved/@support).
- فایل ریسورس `res/drawable/badge_red_premium.png` (نسخه قرمز ۳بعدی مشابه `badge_blue_official` و `badge_yellow_premium`) اضافه شده و در کامپوننت نمایش تیک‌ها با اولویت `Blue -> Yellow -> Red` یا نمایش همزمان کنار هم پشتیبانی شود.
- دکمه «خانه» (`Icons.Rounded.Home` قرمز با برچسب `خانه`) در منوی کشویی / نوار اصلی قرار گیرد. در صورت نبودن تیک قرمز، صفحه قفل شیک با توضیح امکانات و دکمه «بررسی مجدد اشتراک» نمایش داده شود (دکمه پیام به `@support` نگذارید چون `@support` ربات فقط‌خواندنی است).

---

## بخش ۲: قرارداد API سبکِ سرور (`AnimeApiModels.kt` & `ApiService.kt`)

در `ApiService.kt` **فقط** این ۴ اندپوینت سبک را داشته باشید (اندپوینت‌های `anime/list`, `anime/search`, `anime/detail` سمت سرور را حذف/استفاده نکنید):
```kotlin
@GET("anime/access")
suspend fun getAnimeAccess(): ApiEnvelope<AnimeAccessDto>

@GET("anime/sites")
suspend fun getAnimeSites(): ApiEnvelope<AnimeSitesResponseDto>

@GET("anime/bookmarks")
suspend fun getAnimeBookmarks(): ApiEnvelope<AnimeBookmarksResponseDto>

@POST("anime/bookmarks")
suspend fun toggleAnimeBookmark(@Body req: AnimeBookmarkToggleReq): ApiEnvelope<AnimeBookmarkToggleRes>
```

مدل `AnimeSiteDto` دقیقاً منطبق بر پاسخ `GET /anime/sites` در سرور `v3.11.0`:
```kotlin
@JsonClass(generateAdapter = true)
data class AnimeSiteDto(
    @Json(name = "id") val id: Int = 0,
    @Json(name = "site_key") val siteKey: String,
    @Json(name = "name") val name: String,
    @Json(name = "domain") val domain: String = "",
    @Json(name = "base_url") val baseUrl: String,
    @Json(name = "list_path") val listPath: String = "/",
    @Json(name = "page_pattern") val pagePattern: String = "{list}page/{page}/",
    @Json(name = "search_pattern") val searchPattern: String = "{base}/?s={query}",
    @Json(name = "accent_color") val accentColor: String = "#ef4444",
    @Json(name = "icon_emoji") val iconEmoji: String = "🎬",
    @Json(name = "description") val description: String? = null,
    @Json(name = "sort_order") val sortOrder: Int = 0
)
```

---

## بخش ۳: موتور استخراج ۱۰۰٪ روی گوشی — `OnDeviceAnimeEngine.kt` (۷ پارسر اختصاصی دقیق!)

فایل جدید `app/src/main/java/com/example/data/anime/OnDeviceAnimeEngine.kt` را بسازید. این کلاس یک `OkHttpClient` جداگانه (بدون هدر `Authorization` کاردینال، با `User-Agent` مرورگر Chrome، `Accept-Language: fa-IR,fa;q=0.9,en;q=0.8`، تایم‌اوت ۱۵ ثانیه و `followRedirects(true)`) می‌سازد و **تمام ۷ سایت را با پارسر اختصاصیِ تست‌شده روی گوشی کاربر استخراج می‌کند:**

### ۳.۱. مدل‌های یکپارچه خروجی کلاینت
```kotlin
data class AnimeCardItem(
    val siteKey: String,
    val siteName: String,
    val title: String,
    val url: String,
    val poster: String,
    val year: String = "",
    val rating: String = "",
    val badge: String = "",
    val meta: String = "",
    val genres: List<String> = emptyList()
)

data class AnimeDownloadLink(
    val label: String,
    val quality: String,
    val size: String = "",
    val subType: String = "",
    val season: Int = 1,
    val seasonLabel: String = "فصل ۱",
    val episode: Int = 0,
    val episodeLabel: String = "نسخه کامل",
    val url: String,
    val isDir: Boolean = false
)

data class AnimeStreamLink(
    val label: String,
    val quality: String,
    val season: Int = 1,
    val seasonLabel: String = "فصل ۱",
    val episode: Int = 0,
    val episodeLabel: String = "نسخه کامل",
    val thumbnail: String = "",
    val url: String,
    val playerType: String = "web" // "video" (ExoPlayer/HLS/MP4/MKV) | "web" (WebView) | "anime_ninja_vod"
)

data class AnimeEpisodeBucket(
    val episode: Int,
    val label: String,
    val thumbnail: String = "",
    val downloads: List<AnimeDownloadLink>,
    val streams: List<AnimeStreamLink>
)

data class AnimeSeasonBucket(
    val season: Int,
    val label: String,
    val episodes: List<AnimeEpisodeBucket>
)

data class AnimeDetailResult(
    val siteKey: String,
    val siteName: String,
    val url: String,
    val title: String,
    val poster: String,
    val description: String = "",
    val year: String = "",
    val rating: String = "",
    val genres: List<String> = emptyList(),
    val downloads: List<AnimeDownloadLink> = emptyList(),
    val streams: List<AnimeStreamLink> = emptyList(),
    val seasons: List<AnimeSeasonBucket> = emptyList(),
    val episodeGroups: List<Pair<String, String>> = emptyList(), // label -> url (for Anime-Ninja)
    val notice: String = ""
)
```

### ۳.۲. نقشه دقیق ژانرها و کلکسیون‌ها (مشاهده ژانر کمدی، اکشن، فانتزی، ایسکای و...)
ژانرهای مشترک (۱۴ مورد):
`all` (🔥 همه / جدیدترین), `comedy` (😂 کمدی), `action` (⚔️ اکشن), `fantasy` (🧙 فانتزی), `adventure` (🗺️ ماجراجویی), `romance` (💖 عاشقانه), `isekai` (🌀 ایسکای), `drama` (🎭 درام), `supernatural` (👻 ماوراءطبیعی), `mystery` (🕵️ رازآلود), `sci_fi` (🚀 علمی‌تخیلی), `horror` (😱 ترسناک), `shounen` (⚡ شونن), `sports` (⚽ ورزشی).

قانون ساخت URL لیست/ژانر برای هر سایت (`buildListUrl(site, page, genreKey)`):
1. **`anime_ninja` (کلکسیون‌های واقعی سایت):**
   - `all` (ترند): `{base}/category/%D8%AA%D8%B1%D9%86%D8%AF`
   - `new_ep` (قسمت جدید): `{base}/category/%D9%82%D8%B3%D9%85%D8%AA-%D8%AC%D8%AF%DB%8C%D8%AF`
   - `fresh` (تازه‌ها): `{base}/category/%D8%AA%D8%A7%D8%B2%D9%87%E2%80%8C%D9%87%D8%A7`
   - `popular` (معروف‌ها): `{base}/category/%D9%85%D8%B9%D8%B1%D9%88%D9%81`
   - صفحه‌بندی: `?page={page}`
2. **`animster`:**
   - لیست: `{base}/archive/type/anime?page={page}`
   - ژانر: `{base}/archive/genre/{enSlug}?page={page}` (مثلاً `comedy`, `action`, `sci-fi`)
   - جست‌وجو: `{base}/archive/search-advance?search={query}`
3. **`animex`:**
   - لیست: `{base}/anime/` و `{base}/anime/page/{page}/`
   - ژانر: `{base}/genrea/{URLEncoder.encode(persianSlug)}/` (کمدی، اکشن، فانتزی، ماجراجویی، عاشقانه، ایسکای، درام، ماوراءطبیعی، رازآلود، علمی-تخیلی، ترسناک، پسرانه، ورزشی) + `page/{page}/`
   - جست‌وجو: `{base}/?s={query}&post_type=anime`
4. **`f2mtv`:**
   - لیست: `{base}/category/anime-series/` و `page/{page}/`
   - ژانر: `{base}/genres/{enSlug}/` (`sports` -> `sport`, `isekai` -> `fantasy`, `shounen` -> `action`)
5. **`animenub`:**
   - لیست: `{base}/` و `{base}/page/{page}/`
   - ژانر: `{base}/genre/{enSlug}` (`shounen` -> `boys`)
6. **`hexdl` و `zardfilm`:**
   - لیست: `{base}/anime/` و `page/{page}/`
   - ژانر: `{base}/genre/{enSlug}/`

---

### ۳.۳. مشخصات دقیق پارسر اختصاصی هر ۷ سایت (رفع ریشه‌ای همه باگ‌ها!)

#### ۱) **`anime_ninja` (`watch.anime-ninja.org`) — رفع مشکل لود نشدن پوسترها و پخش قسمت‌ها**
- **دیکد Base64 پوسترها (حیاتی!):**
  تصاویر سایت روی `https://www.anime-ninja.com/media/{p|r/1280|v/320|v/768}/<URL_SAFE_BASE64>.webp` هستند. با Regex:
  ```kotlin
  private val NINJA_MEDIA_RE = Regex("""/media/(?:p|r/\d+|v/\d+)/([A-Za-z0-9_-]{12,})\.(?:webp|jpe?g|png)""", RegexOption.IGNORE_CASE)
  fun decodeAnimeNinjaPoster(rawUrl: String): String {
      val m = NINJA_MEDIA_RE.find(rawUrl) ?: return fixDoubleSlash(rawUrl)
      return runCatching {
          val decoded = String(android.util.Base64.decode(m.groupValues[1], android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP))
          if (decoded.startsWith("http://") || decoded.startsWith("https://")) fixDoubleSlash(decoded) else rawUrl
      }.getOrDefault(rawUrl)
  }
  ```
  این کد URL را مستقیم به **`https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/...jpg`** تبدیل می‌کند که **۱۰۰٪ پوسترها با سرعت فوری و بدون خرابی لود می‌شوند!**
- **لیست کارت‌ها:** انتخاب `a[href*="/watch/"]` با سگمنت‌های `/watch/{code}/{slug}` (حذف تکراری‌ها و نرمال‌سازی `/watch/{code}/{slug}/{ep}` به آدرس سریال).
- **جزئیات و قسمت‌ها:** استخراج تمام `a[href^="/watch/{code}/{slug}/"]` که سگمنت چهارم آن‌ها عددی است (`/1`, `/2`, ...) همراه با thumbnail دیکدشده و تشخیص `vip-subscription`، به‌علاوه استخراج گروه‌های قسمت (`a[href*="episode_group="]`) و اسکن صفحه برای `.m3u8`/`.mp4` مستقیم. هنگام کلیک کاربر روی پخش آنلاین یک قسمت، اگر `.m3u8` داشت در ExoPlayer و در غیر این صورت صفحه قسمت را در WebView داخلی (با پشتیبانی Fullscreen Video) باز کنید.

#### ۲) **`animster` (`animster.com`) — رفع کامل استخراج نشدن لینک‌های دانلود**
- خواندن JSON صفت `data-page` از تگ `#app[data-page]` (Inertia.js) با `org.json.JSONObject`:
  - **لیست و ژانر:** `props.posts.data` → آرایه آیتم‌ها (`slug`, `title`/`name`, `image`, `summery`, `year`, `rate`, `vip`, `genres`).
  - **جزئیات — کلیدهای خط‌تیره‌دار دقیق (ریشه باگ قبلی!):**
    - مسیر سریال: `props.posts.serial_dl` → هر آبجکت فصل دارای `"season-name"` و آرایه `"dl-links"` است.
    - هر آیتم قسمت در `"dl-links"` دارای `"episode"`, `"farsi"`, `"subtitle"`, `"online_link_1080"`, `"online_link_720"`, `"online_link_480"`, `"online_link_serial"` و آرایه `"quality"` است.
    - هر آیتم کیفیت در `"quality"` دارای `"quality-name"`, `"serial_size"` و **`"quality-dl-link"`** است!
    - **نرمال‌سازی اسلش دوتایی:** `url.replace(Regex("^(https?://[^/]+)/{2,}"), "$1/")` تا `https://nl1.animster.com//dl2/...` به `https://nl1.animster.com/dl2/...` تبدیل شود!
    - مسیر سینمایی: `props.posts.film_dl` و `props.posts.link`.
    - مسیر پخش آنلاین فالبک: `{base}/anime/{slug}/watch/{seasonNum}/{epNum}`.

#### ۳) **`animex` (`animex.ing`) — رفع کامل لینک‌های دانلود و پوشه‌های `?dir=`**
- لینک‌های `https://animexstream.top/api/redirect?url=<encoded>` را **Unwrap** کنید (استخراج پارامتر `url`).
- لینک‌های مستقیم `.mp4`/`.mkv` (فیلم‌های سینمایی مثل Totoro) را مستقیم به عنوان `AnimeDownloadLink(isDir = false)` و `AnimeStreamLink(playerType = "video")` ثبت کنید.
- لینک‌های دایرکتوری سریال (`?dir=...` روی `sr2.whispersunderthemoon.cloud`) را به عنوان `AnimeDownloadLink(isDir = true)` ثبت کنید و **به‌صورت خودکار (تا ۳ پوشه اول، با `async` موازی روی گوشی کاربر!) صفحه دایرکتوری را Fetch کرده و تمام فایل‌های `.mkv`/`.mp4` داخل آن (`S01E01` تا پایان فصل)** را استخراج و به `downloads` اضافه کنید! اگر سرور پوشه خطا داد، دکمه شفاف **`📁 باز کردن پوشه فایل‌های کیفیت X`** و دکمه **`⚡ استخراج فایل‌ها`** نمایش داده شود.

#### ۴) **`f2mtv` (`www.f2mtv.top`) — رفع کامل استخراج نشدن انیمه‌ها و لینک‌ها**
- **لیست کارت‌ها:** فقط روی لینک‌های `a[href*="/series/"]` و `a[href*="/movies/"]` درون `article` / `.post` قفل کنید (**هرگز** لینک‌های `/genres/...` را به عنوان انیمه برنگردانید!). پوستر از `data-src`/`src` روی `intocdn.top`، امتیاز (`7.7/10`)، سال و تگ `قسمت X فصل Y` استخراج شود و عبارات اضافی «دانلود سریال ... بدون سانسور با زیرنویس فارسی چسبیده» از عنوان پاک شوند.
- **جزئیات:** استخراج تمام لینک‌های مستقیم `.mkv`/`.mp4` (سرور `*.abrtech.top`) همراه با شماره فصل، قسمت، کیفیت (`1080p`/`720p`/`480p`)، حجم و دوبله/زیرنویس. **تمام لینک‌های حاوی `?playit=` یا `/profile/` را رد کنید** (چون نیاز به لاگین+CAPTCHA در سایت دارند)؛ در عوض لینک مستقیم `.mkv` هم برای دانلود و هم برای پخش مستقیم با ExoPlayer عرضه شود.

#### ۵) **`hexdl` (`hexdl.com`) — رفع ۱۰۰٪ برچسب فصل و قسمت برای همه پخش‌های آنلاین!**
- در پارس باکس دانلود HexDL، دو پاس (Two-Pass) اجرا کنید:
  - **پاس اول (دانلودها):** برای هر لینک `.mkv`/`.mp4`، شماره فصل و قسمت و کیفیت را از نام فایل (`S02E01`, `E05`)، متن سطر و هدر آکاردئون والد (`فصل اول`، `فصل دوم`، `کیفیت 720p`) استخراج کرده و درون یک `Map<Element, RowMeta>` به والد سطر (`li`/`tr`/`.dl-item`/`.dl-row`) وصل کنید.
  - **پاس دوم (پخش آنلاین):** برای هر دکمه «پخش آنلاین»، ابتدا `season`, `episode`, `quality` را از `rowMetaMap[row]` (لینک دانلود هم‌ردیفش) و سپس از URL و متن سطر/والد به ارث ببرید؛ و **یک شمارنده بیشینه (`maxEpPerSeasonQuality`)** نگه دارید تا اگر دکمه پخش آنلاینی در سطری بدون لینک دانلود بود، به‌صورت ترتیبی دقیق ادامه پیدا کند (`قسمت ۱`، `قسمت ۲`، `قسمت ۳`...)!
  - خروجی هر دکمه پخش آنلاین **همیشه** شامل عنوان شفاف **`فصل X • قسمت Y — پخش آنلاین (720p)`** باشد.
  - در صورت وجود متن «فیلترشکن را خاموش کنید» در صفحه، بنر راهنمای دوستانه در `notice` نشان داده شود.

#### ۶) **`zardfilm` (`zardfilm.in`) — رفع کامل استخراج لینک‌ها**
- حذف کامل لینک‌های `header`, `nav`, `footer`, `aside`, `.sidebar`, `.related-posts` و لینک‌های `.apk`, «دانلود اپلیکیشن», «خرید اشتراک», تلگرام و لینک‌های صفحه‌داخلی غیرپخش.
- خواندن `href`, `data-url`, `data-href`, `data-link`, `data-stream` و اسکن `<script>` در صورت خالی بودن DOM.
- استخراج دقیق کیفیت (`1080p`/`720p`/`480p`), حجم (`420 MB`), فصل و قسمت از سطر والد، و تشخیص خودکار برچسب `ویژهٔ مشترکان` و پیام آی‌پی ایران برای نمایش در `notice`.

#### ۷) **`animenub` (`animenub.ir`)**
- استخراج مستقیم لینک‌های `.mkv` سرور `dl2.gamenub.ir` تفکیک‌شده بر اساس فصل/قسمت/کیفیت (`1080p`/`720p`/`480p`) و لینک‌های پخش آنلاین `/playonline?id=...&season=S&ep=E` با برچسب دقیق فصل و قسمت.

---

## بخش ۴: بازطراحی سینمایی UI بخش «خانه» در Jetpack Compose (`AnimeHomeScreen.kt` & `AnimeDetailScreen.kt`)

### ۴.۱. نمای اصلی `AnimeHomeScreen.kt` (ویترین + مشاهده همه + ژانرها!)
1. **TopBar مدرن:**
   - عنوان `خانه • کاردینال انیمه` + چیپ سبز کوچک **`⚡ پردازش روی گوشی شما`** + روزهای باقی‌مانده تیک قرمز.
   - سوییچر تب: `🎬 مرور` | `❤️ علاقه‌مندی‌ها (N)` + دکمه تازه‌سازی.
2. **نوار جست‌وجو + نوار چیپ‌های ۷ سایت فعال (بدون MovieToon) + نوار افقی ژانرها/کلکسیون‌ها:**
   - چیپ‌های ژانر (`🔥 همه`, `😂 کمدی`, `⚔️ اکشن`, `🧙 فانتزی`, `🗺️ ماجراجویی`, `💖 عاشقانه`, `🌀 ایسکای`, `🎭 درام`, `👻 ماوراءطبیعی`, ...).
   - برای `Anime-Ninja` کلکسیون‌های واقعی (`🔥 ترند شده`, `🆕 قسمت جدید`, `✨ تازه‌ها`, `⭐ معروف‌ها`).
3. **حالت «ویترین سینمایی» (`Showcase` — صفحه ۱ وقتی ژانر روی `all` است):**
   - **کارت بنر ویژه (Hero Spotlight Banner):** پس‌زمینه بلور پوستر + گرادیانت تیره + پوستر شارپ کناری + عنوان + امتیاز ★ + سال + ژانرها + دکمه‌های **`▶ مشاهده قسمت‌ها و دانلود`** و **`♡ علاقه‌مندی`**.
   - **ردیف افقی `LazyRow` — «🆕 جدیدترین‌های [نام سایت]»** همراه با دکمه واضح **`مشاهده همه ←`** در هدر ردیف (کلیک روی آن وارد نمای گرید کامل صفحه‌بندی‌شده می‌شود!).
   - **بخش «🎭 مرور بر اساس ژانر»:** کارت‌های گرادیانت رنگی ۲ستونه/افقی با عنوان واضح مثل **`😂 مشاهده ژانر کمدی`**, **`⚔️ مشاهده ژانر اکشن`**, **`🧙 مشاهده ژانر فانتزی`**, **`💖 مشاهده ژانر عاشقانه`**, **`🌀 مشاهده ژانر ایسکای`**, **`🗺️ مشاهده ژانر ماجراجویی`** + دکمه **`مشاهده کل آرشیو ←`**.
   - **ردیف افقی `LazyRow` — «⭐ برگزیده‌ها و پرطرفدارها»** با دکمه **`مشاهده همه ←`**.
4. **حالت «مشاهده همه» و «مشاهده ژانر خاص» (`GridView`):**
   - هدر واضح مثلاً **`😂 ژانر کمدی — Animster (۲۴ عنوان)`** همراه با دکمه **`← بازگشت به ویترین`**.
   - `LazyVerticalGrid(columns = GridCells.Adaptive(148.dp))` با صفحه‌بندی **`صفحه قبل`** / **`صفحه بعد`**.

### ۴.۲. صفحه جزئیات `AnimeDetailScreen.kt` (گروه‌بندی منظم فصل → قسمت!)
1. **هدر سینمایی:** پوستر واضح (دیکدشده برای `anime-ninja`)، عنوان، امتیاز، سال، چیپ‌های ژانر، خلاصه داستان، دکمه علاقه‌مندی و دکمه باز کردن صفحه اصلی در مرورگر.
2. **کارت راهنمای شفاف (`notice`):** در صورت نیاز به خاموش بودن فیلترشکن (HexDL / ZardFilm) یا VOD آنلاین (Anime-Ninja) یا پوشه‌بندی (Animex).
3. **پلیر داخلی:**
   - برای لینک‌های مستقیم `.mp4` / `.mkv` / `.m3u8`: پخش در **Media3 ExoPlayer** داخلی با هدر مشخص‌کننده فصل و قسمت در حال پخش (`▶ فصل ۲ • قسمت ۵`).
   - برای صفحات پخش آنلاین وب (`playerType == "web"` / `"anime_ninja_vod"`): پخش در **WebView داخلی** با پشتیبانی Fullscreen و JavaScript + دکمه باز کردن در مرورگر بیرونی.
4. **تب‌های فصل (`فصل ۱`, `فصل ۲`, ...) + نوار فیلتر کیفیت (`همه`, `1080p`, `720p`, `480p`) + سوییچر محدوده قسمت‌های Anime-Ninja (`1-50`, `51-100`, ...).**
5. **کارت‌های منظم هر قسمت (`AnimeEpisodeBucket`):**
   - در هر کارت قسمت: تصویر کوچک قسمت (در صورت وجود)، بج شماره قسمت (`قسمت ۱`)، عنوان کامل (`فصل ۱ — قسمت ۱`)، و ردیف `FlowRow` دکمه‌ها:
     - دکمه قرمز واضح پخش آنلاین: **`▶ پخش آنلاین فصل ۱ • قسمت ۱ (720p)`**
     - دکمه‌های سبز دانلود مستقیم با تفکیک کیفیت و حجم: **`⬇ 1080p`**, **`⬇ 720p (136 MB)`**, **`⬇ 480p`** (با استفاده از `DownloadManager` اندروید یا مرورگر + دکمه کپی لینک)
     - برای پوشه‌های `?dir=` انیمکس: **`📁 پوشه 1080p x265`** + دکمه **`⚡ استخراج فایل‌ها`**!

---

## چک‌لیست تست نهایی قبل از تحویل APK `v4.5.0`
1. **تأیید صفر٪ فشار هاست:** در Logcat/Network Inspector مطمئن شوید هیچ درخواستی به `best-zone.ir/messenger/api/v1/anime/{list,search,detail,poster}` ارسال **نمی‌شود** و فقط `/anime/access`، `/anime/sites` و `/anime/bookmarks` فراخوانی می‌شوند.
2. **حذف کامل MovieToon:** مطمئن شوید در لیست سایت‌ها دقیقاً ۷ سایت (`Animex`, `AnimeNub`, `F2MTV`, `HexDL`, `Animster`, `ZardFilm`, `Anime-Ninja`) نمایش داده می‌شوند و هیچ اثری از `MovieToon` نیست.
3. **تست پوسترها و لینک‌های هر ۷ سایت:**
   - `Anime-Ninja`: تمام پوسترها از `s4.anilist.co` لود شوند و لیست قسمت‌ها (`/1`, `/2`, ...) با پخش آنلاین باز شود.
   - `Animster`: `One Punch Man` و ژانر `کمدی` لود شوند و ۳۳ لینک دانلود `.mkv` بدون `//dl2/` استخراج شوند.
   - `Animex`: ژانر `/genrea/کمدی/` لود شود؛ پوشه‌های `?dir=` سریال‌ها استخراج یا با دکمه شفاف پوشه نمایش داده شوند؛ فیلم‌های سینمایی `.mp4` مستقیم پخش/دانلود شوند.
   - `F2MTV`: لیست `/category/anime-series/` کارت‌های تمیز `/series/` با پوستر `intocdn.top` نشان دهد و لینک‌های مستقیم `.mkv` (بدون `?playit=`) کار کنند.
   - `HexDL`: هر دکمه پخش آنلاین به‌صورت شفاف شماره **فصل و قسمت** خودش را بنویسد (`فصل X • قسمت Y — پخش آنلاین`).
   - `ZardFilm`: هیچ لینک `.apk`/اپلیکیشنی وارد لیست نشود و لینک‌های باکس دانلود و پخش آنلاین استخراج شوند.
   - `AnimeNub`: لینک‌های `dl2.gamenub.ir` و پخش آنلاین `/playonline` با فصل و قسمت دقیق نمایش داده شوند.
4. **تست دیزاین جدید:** کلیک روی دکمه‌های «مشاهده همه ←» و کارت‌های «مشاهده ژانر کمدی / اکشن / ...» و بازگشت به ویترین در هر ۷ سایت روان و بدون کرش کار کند.
5. بیلد موفق `./gradlew assembleRelease` بدون خطای کامپایل.
