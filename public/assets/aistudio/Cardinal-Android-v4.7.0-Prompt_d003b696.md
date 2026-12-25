# پرامپت جامع آپدیت کاردینال اندروید نسخه `4.7.0` (`versionCode = 470`)
### رفع هر ۵ باگ موتور انیمه + کپی یک‌جای لینک‌های یک کیفیت + اشتراک‌گذاری کارت انیمه داخل پیام‌رسان (با قفل تیک قرمز) + بازطراحی سینمایی و کاربرپسند بخش «خانه»

> **مخزن هدف:** `https://github.com/mhmdrdapaydar324-bit/apk` (پایه: کامیت `1272fad` — نسخه `4.6.0` / `versionCode = 460`)
> **اصل کلیدی حفظ‌شده:** استخراج ۱۰۰٪ روی دستگاه کاربر (`OnDeviceAnimeEngine`) با صفر فشار روی هاست، سازگار با وب نسخه `v3.15.0`، و حفظ کامل تمام قابلیت‌های فعلی برنامه (چت، تماس، وضعیت، نشان‌های آبی/زرد/قرمز، دانلودمنیجر، ExoPlayer، WebView و بهینه‌سازی Low-RAM).

---

## ۱. ارتقای نسخه (`app/build.gradle.kts`)
در `app/build.gradle.kts`:
- `versionCode = 470`
- `versionName = "4.7.0"`

---

## ۲. رفع باگ #۱: استخراج کامل لینک‌های دانلود و پخش مستقیم در `F2MTV`

### علت ریشه‌ای در کد فعلی (`OnDeviceAnimeParsers.kt` خطوط ۶۷۸–۷۷۴):
- تابع `parseF2mtvDetail` فعلاً فقط لینک‌هایی را می‌پذیرد که مستقیم به `.mkv`/`.mp4` ختم شوند (`if (!VIDEO_EXT_RE.containsMatchIn(href)) continue`) و کل ساختار واقعی سایت Film2Media / `f2mtv.top` یعنی **`.download-list`** و **`a[download]`** و دامنه‌های دانلودی (`abrtech.top`, `dl.*`, `dadenegar.top`, `?dl=`, `/dl/`) و دکمه‌های «لینک مستقیم / دانلود با کیفیت» را نادیده می‌گیرد!
- همچنین در `parseF2mtvList` قالب جدید `article.entry` + `a.stretched-link` + `h2.entry-title` + `figure.entry-cover img` پوشش داده نشده بود.

### اصلاح دقیق در `app/src/main/java/com/example/data/anime/OnDeviceAnimeParsers.kt`:
1. در **`parseF2mtvList`**:
   - علاوه بر سلکتورهای قبلی، `article.entry` را اضافه کنید و لینک اصلی را اول از `a.stretched-link[href]` سپس `h2.entry-title a`, `a[href*="/series/"]`, `a[href*="/movies/"]` بخوانید.
   - پوستر را از `figure.entry-cover img` (با `data-src` / `data-lazy-src` / `src`) و عنوان را از `h2.entry-title` یا `figure.entry-cover figcaption` بخوانید.
   - بج دوبله را از `i.icon[title*=دوبله]` یا متن کارت تشخیص دهید.
2. در **`parseF2mtvDetail`** یک استخراج‌کننده **۳ لایه** پیاده‌سازی کنید (هم برای فیلم‌ها و هم برای سریال‌های انیمه):
   - **لایه ۱ (ساختار اصلی Film2Media / F2MTV):** روی تمام `.download-list, .dl-box, .download-box, [class*=download-list], [class*=dlbox]` حلقه بزنید:
     - عنوان بخش/فصل را از `.title, h2, h3, h4, summary, .head` بخوانید.
     - روی تمام `li, tr, .dl-row, .item` حلقه بزنید.
     - کیفیت را اول از `span` حاوی «کیفیت» (`nextElementSibling()?.text()`) سپس از نام فایل/متن ردیف استخراج کنید.
     - تمام لینک‌های `a[download][href]` و `a[href]` دارای متن «دانلود / لینک مستقیم / کیفیت» یا پسوند ویدیو/آرشیو یا دامنه `abrtech.top` / `dl*.` / `dadenegar` را استخراج کنید.
   - **لایه ۲ (اسکن گسترده صفحه):** روی تمام `a[href], [data-url], [data-href], [data-link]` حلقه بزنید و هر لینکی که `a[download]` باشد یا `VIDEO_EXT_RE` بخورد یا `abrtech.top` / `dl\d*\.` / `dadenegar` / `/dl/` / `[?&]dl=` داشته باشد یا متنش شامل «لینک مستقیم / دانلود قسمت / دانلود با کیفیت» باشد (به جز `/profile/`, `?playit=`, `/trailer`, `.apk`, `subzone.ir`, `t.me/`) را استخراج کنید.
   - **لایه ۳ (فالبک اسکریپت/HTML خام):** اگر دو لایه قبل خالی ماند، با regex تمام URLهای `.mkv`/`.mp4`/`.m3u8` داخل `html.replace("\\/", "/")` را استخراج کنید.
   - برای **هر لینک دانلود ویدیویی یا CDN دانلودی**، یک `AnimeStreamLink` با `playerType = "video"` (یا `"web"` برای غیرفایل مستقیم) بسازید تا **هم دانلود و هم پخش آنلاین مستقیم** در `F2MTV` کامل کار کند!

---

## ۳. رفع باگ #۲: نمایش نام دقیق و واقعی پوشه‌ها و فایل‌ها در `Animex` (+ پخش مستقیم فایل‌های پوشه)

### علت ریشه‌ای در کد فعلی (`OnDeviceAnimeParsers.kt` خط ۵۹۸ و `OnDeviceAnimeEngine.kt` خط ۱۶۵):
- در `parseAnimexDetail` خط ۵۹۸ نوشته شده بود:
  `label = if (isDir) "پوشه فایل‌های کیفیت $quality" else ...`
  و هیچ‌کدام از اطلاعات واقعی پوشه (آخرین سگمنت دیکدشده پارامتر `?dir=...` مثل `1080 x265`، متن ردیف والد `P2` مثل `دانلود با کیفیت 1080p x265`، و عنوان باکس `P3` مثل `فصل اول — زیرنویس چسبیده فارسی` یا `نسخه BluRay`) نمایش داده نمی‌شد!
- همچنین در `OnDeviceAnimeEngine.kt -> fetchDetail` و `AnimeHubViewModel.kt -> extractAnimexDir`، وقتی فایل‌های داخل پوشه استخراج می‌شوند، فقط به `downloads` اضافه می‌شدند و **لینک پخش آنلاین مستقیم (`streams`)** برای فایل‌های استخراج‌شده ساخته نمی‌شد!

### اصلاح دقیق:
1. در **`OnDeviceAnimeParsers.kt -> parseAnimexDetail`**:
   - برای هر لینک پوشه (`?dir=...`)، پارامتر `dir` را از URI بگیرید و URL-decode کنید (`+` → فاصله)، سپس **آخرین سگمنت مسیر پوشه** (مثلاً `1080 x265`, `720 x265`, `480`, `Season 2 - 1080p SoftSub`) را استخراج کنید.
   - متن `row` (`a.parent()?.parent()?.text()`) و `box` (`row.parent()?.text()`) را بررسی کنید تا تگ‌های `x265` / `10bit` / `BluRay` / `WEB-DL` / `زیرنویس چسبیده` / `دوبله` استخراج شوند.
   - `label` پوشه را دقیق و توصیفی بسازید:
     **`"📁 پوشه «$cleanFolderName»"`** + برچسب فصل/نسخه/زیرنویس (مثلاً `"📁 پوشه «1080 x265» • زیرنویس چسبیده فارسی"` یا `"📁 پوشه «Season 2 - 720p»"`).
   - برای لینک‌های مستقیم (فایل تکی سینمایی یا قسمتی)، نام واقعی کیفیت + کدک + نسخه + حجم + نوع زیرنویس را در `label` قرار دهید (مثلاً `"نسخه BluRay — 1080p (1.30 GB) • زیرنویس چسبیده"` یا `"قسمت ۱ — 1080p x265 (240 MB)"`) و **حتماً** برای هر فایل ویدیویی، همزمان یک `AnimeStreamLink` با `playerType = "video"` بسازید.
   - در **`parseAnimexDirectory`**: برای هر فایل استخراج‌شده داخل پوشه، نام فایل دیکدشده، کدک (`x265` / `10bit`) و کیفیت واقعی را در `label` حفظ کنید تا فایل‌های مختلف یک قسمت از هم متمایز باشند!
2. در **`OnDeviceAnimeEngine.kt -> fetchDetail`** و **`AnimeHubViewModel.kt -> extractAnimexDir`**:
   - هر زمان فایل‌های ویدیویی (`.mkv`/`.mp4`/`.m3u8`) از پوشه `Animex` استخراج شدند، **به‌صورت خودکار** برای هر کدام یک `AnimeStreamLink(..., playerType = "video")` نیز به `streams` اضافه و `seasons` بازسازی شود!

---

## ۴. رفع باگ #۳: نمایش دقیق و درست امتیاز در `Animster` کنار عکس (حذف کامل `null` و `[]`)

### علت ریشه‌ای قطعی کشف‌شده روی JSON زنده `animster.com` (`OnDeviceAnimeParsers.kt` خطوط ۲۴۲ و ۳۰۷):
- در JSON زنده `animster.com`، فیلدهای سطح اول `"rate": null`، `"year": null` و `"imdb": []` هستند و امتیاز واقعی در **`post_meta[0].mal_rating`** و **`post_meta[0].score`** (مثلاً `"7.81"`, `"7.61"`, `"7.2"`) قرار دارد!
- در `org.json.JSONObject` اندروید، `obj.optString("rate")` برای مقدار `null` رشته **`"null"`** و برای آرایه خالی `[]` رشته **`"[]"`** برمی‌گرداند! در نتیجه کنار عکس‌ها امتیاز خراب (`★ null` یا `★ []`) نمایش داده می‌شد!

### اصلاح دقیق در `OnDeviceAnimeParsers.kt` و `AnimeSiteHelpers.kt`:
1. یک تابع کمکی **`cleanJsonStr(obj: JSONObject?, key: String): String`** در `OnDeviceAnimeParsers.kt` اضافه کنید:
   ```kotlin
   private fun cleanJsonStr(obj: JSONObject?, key: String): String {
     if (obj == null || !obj.has(key) || obj.isNull(key)) return ""
     val raw = obj.opt(key) ?: return ""
     if (raw is JSONArray || raw is JSONObject) return ""
     val s = raw.toString().trim()
     return if (s.equals("null", true) || s == "[]" || s == "{}") "" else s
   }
   ```
2. یک تابع **`cleanValidRating(raw: String): String`** در `AnimeSiteHelpers.kt` اضافه کنید که فقط اعداد اعشاری معتبر بین `0.1` تا `10.0` (مثل `7.81` یا `8.5`) را برگرداند و برای هر چیز نامعتبر (`null`, `[]`, `0`, متن) `""` برگرداند!
3. در **`parseAnimsterList`** و **`parseAnimsterDetail`**:
   - آبجکت متادیتا را بخوانید: `val meta0 = obj.optJSONArray("post_meta")?.optJSONObject(0)`
   - امتیاز را به این ترتیب اولویت استخراج و با `cleanValidRating` پاکسازی کنید:
     1. `cleanJsonStr(meta0, "mal_rating")`
     2. `cleanJsonStr(meta0, "score")`
     3. `cleanJsonStr(meta0, "imdb_rating")`
     4. `cleanJsonStr(obj, "rate")`
     5. `cleanJsonStr(obj, "imdb")`
   - سال (`year`) را هم با `cleanJsonStr(obj, "year")` (و اگر آرایه بود از اولین آیتم معتبر آرایه `year`) بخوانید تا هرگز `"null"` نشود!
4. در **`AnimeHomeScreen.kt`** و **`AnimeDetailOverlay.kt`**: هر جا بج امتیاز (`★`) نمایش داده می‌شود، حتماً `AnimeSiteHelpers.cleanValidRating(item.rating).takeIf { it.isNotBlank() }` چک شود!

---

## ۵. رفع باگ #۴: لود نشدن تصاویر `Anime-Ninja` در بخش «ترند شده» + رفع قطعی کار نکردن «پخش آنلاین» و افزودن «دانلود» در `Anime-Ninja`

### علت ریشه‌ای اول (تصاویر ترند شده در `Anime-Ninja`):
1. روی اینترنت ایران (بدون فیلترشکن)، هم `s4.anilist.co` و هم دامنه‌های WordPress (`i0.wp.com` / `i1.wp.com` / `i2.wp.com`) در برخی اپراتورها فیلتر یا بسیار کند هستند؛ در حالی که **آدرس اصلی خود سایت ایرانی `https://www.anime-ninja.com/media/p/<base64>.webp`** دقیقاً برای همین توسط خود سایت پروکسی شده و روی اینترنت ایران **فوراً و مستقیم** لود می‌شود!
2. در نسخه `4.6.0`، `decodeAnimeNinjaPoster` آدرس اصلی `/media/p/...webp` را دور می‌ریخت و فقط `i0.wp.com -> i1.wp.com -> i2.wp.com -> s4.anilist.co` می‌ساخت — پس برای کاربران بدون فیلترشکن هر ۴ مرحله شکست می‌خورد!
3. علاوه بر این در `AnimePosterImage.kt`، استفاده از `SubcomposeAsyncImage` بدون `key(currentUrl)` و `rememberUpdatedState` باعث می‌شد هنگام اسکرول `LazyRow` (بخش ترند شده!) مرحله بعدی فالبک به‌درستی رفرش نشود.

### اصلاح دقیق تصاویر `Anime-Ninja`:
1. در **`OnDeviceAnimeParsers.kt -> parseAnimeNinjaList` و `parseAnimeNinjaDetail`**:
   - آدرس اصلی پروکسی‌شده **`https://www.anime-ninja.com/media/...`** را **بدون دور ریختن** به عنوان `poster` / `thumbnail` نگه دارید!
2. در **`AnimeSiteHelpers.kt -> posterFallbackChain(url: String)`**:
   - وقتی `url` شامل `anime-ninja.com/media/` بود، Base64 آن را به `decodedOrigin` (مثلاً `https://s4.anilist.co/...` یا `https://vod.ninjaotaku.com/...`) دیکد کنید و این **زنجیره ۵ مرحله‌ای ضدشکست (هم بدون فیلترشکن و هم با فیلترشکن!)** را برگردانید:
     1. **`url` اصلی** (`https://www.anime-ninja.com/media/...` — با هدر `Referer: https://www.anime-ninja.com/` ← روی اینترنت ایران در یک لحظه لود می‌شود!)
     2. **`https://i0.wp.com/<decodedOrigin>`** (بدون Referer ← برای کاربران با فیلترشکن یا افت موقت نینجا!)
     3. **`https://i1.wp.com/<decodedOrigin>`** (بدون Referer)
     4. **`https://i2.wp.com/<decodedOrigin>`** (بدون Referer)
     5. **`decodedOrigin` خام** (`https://s4.anilist.co/...` بدون Referer)
   - در **`refererForPoster(posterUrl, siteBaseUrl)`**: برای `anime-ninja.com/media/` مقدار `"https://www.anime-ninja.com/"` برگرداند، و برای `.wp.com/` و `anilist.co` مقدار `null` برگرداند!
3. در **`AnimePosterImage.kt`**:
   - `attemptIdx` را با `remember(url)` تعریف کنید، `val currentAttempt by rememberUpdatedState(attemptIdx)` استفاده کنید، و داخل `key(currentUrl)` از `SubcomposeAsyncImage` (یا `AsyncImage` داخل `Box` با پس‌زمینه placeholder، که سبک‌تر و در `LazyRow` بسیار سریع‌تر و بدون باگ recomposition است!) استفاده کنید تا روی `onError` بلافاصله با URL بعدی در زنجیره لود مجدد انجام شود!

### علت ریشه‌ای دوم (کار نکردن پخش آنلاین `Anime-Ninja` در `AnimeVideoPlayerDialog.kt`):
1. در `AnimeVideoPlayerDialog.kt` (خط ۱۰۶)، `DefaultHttpDataSource.Factory` هیچ هدر **`Referer: https://www.anime-ninja.com/`** و **`Origin: https://www.anime-ninja.com`** نمی‌فرستد! سرور `vod2.anime-ninja.org` درخواست‌های `master.m3u8` و سگمنت‌های ویدیو را بدون این هدرها با **`403 Forbidden`** رد می‌کند!
2. در خط ۱۳۰، استفاده مستقیم از `HlsMediaSource.Factory(httpFactory).createMediaSource(itemBuilder.build())` باعث می‌شود **`subtitleConfigurations` (فایل `.vtt` فارسی) توسط `HlsMediaSource` نادیده گرفته یا باعث خطای پخش شود** (در Media3 فقط `DefaultMediaSourceFactory` روی `setMediaItem(...)` هم HLS و هم زیرنویس خارجی VTT را با `MergingMediaSource` ترکیب می‌کند!).

### اصلاح دقیق پخش آنلاین + دانلود `Anime-Ninja`:
1. در **`AnimeVideoPlayerDialog.kt`**:
   - پارامتر `refererUrl: String = ""` اضافه کنید و برای هر لینک `anime-ninja` / `vod2.anime-ninja.org` یا سایر سایت‌ها هدرهای زیر را روی `DefaultHttpDataSource.Factory().setDefaultRequestProperties(...)` ست کنید:
     - `"Referer" to effectiveReferer` (مثلاً `"https://www.anime-ninja.com/"`)
     - `"Origin" to effectiveOrigin` (مثلاً `"https://www.anime-ninja.com"`)
     - `"Accept" to "*/*"`
   - برای پخش HLS + زیرنویس `.vtt`: از `DefaultMediaSourceFactory(context).setDataSourceFactory(httpFactory)` استفاده کرده و **`setMediaItem(itemBuilder.build())`** (با `MimeTypes.APPLICATION_M3U8` برای `.m3u8`) صدا بزنید تا زیرنویس فارسی `.vtt` بی‌نقص روی استریم HLS نمایش داده شود!
   - اگر ExoPlayer روی استریم خطا داد، یک دکمه واضح **«🌐 باز کردن در مرورگر داخلی (WebView)»** و **«پلیر خارجی (MX / VLC)»** در همان صفحه خطا باشد (و اگر استریم در حال بارگذاری خطای 403/شبکه داد کاربر با ۱ کلیک به WebView با کوکی و Referer اصلی منتقل شود).
2. در **`OnDeviceAnimeEngine.kt -> resolveAnimeNinjaStream`**:
   - علاوه بر `html.replace("\\/", "/")`، کاراکترهای escaped مثل `\\u002F` را نیز به `/` تبدیل کنید!
   - اگر صفحه `/watch/{code}/{slug}/{ep}` دارای لینک `.mp4`/`.mkv` مستقیم بود آن را نیز برگرداند (`directMp4Url`) و اگر نبود `master.m3u8` + بهترین زیرنویس فارسی `.vtt` (فیلتر کردن `storyboard.vtt` و `sprite` و `thumb`!) را برگرداند!
3. در **`AnimeDetailOverlay.kt` و `AnimeHubViewModel.kt`**:
   - برای هر قسمت `Anime-Ninja` در کنار دکمه **«▶ پخش آنلاین»**، دکمه **«⬇ دانلود / کپی لینک مستقیم»** قرار دهید که با کلیک روی آن `resolveAnimeNinjaStream` اجرا شود و لینک مستقیم `master.m3u8` (یا `.mp4`) + زیرنویس `.vtt` را برای دانلود (ارسال به دانلودمنیجر یا کپی برای 1DM/ADM/VLC) در اختیار کاربر بگذارد!

---

## ۶. قابلیت‌های همگانی الزامی (روی همه ۷ سایت)

### الف) داشتن هم «دانلود» و هم «پخش آنلاین» برای تمام سایت‌ها:
- اطمینان حاصل کنید هر ۷ سایت (`anime_ninja`, `animster`, `animex`, `animenub`, `hexdl`, `zardfilm`, `f2mtv`) در صفحه جزئیات برای قسمت‌ها/فیلم‌ها **هم دکمه دانلود و هم دکمه پخش آنلاین** دارند:
  - هر جا لینک مستقیم ویدیویی (`.mkv`/`.mp4`/`.m3u8`) در `downloads` بود و در `streams` نبود، خودکار یک `AnimeStreamLink(..., playerType = "video")` بسازید (پخش مستقیم در ExoPlayer).
  - در `HexDL`: لینک‌های `hexdl.com/player/...` به دلیل هدر `CSP: frame-ancestors 'none'` حتماً با `openInChromeCustomTab` یا صفحه Top-Level WebView باز شوند، و فایل‌های `.mkv`/`.mp4` مستقیم در ExoPlayer پخش شوند.

### ب) کپی یک‌جای همه لینک‌های یک کیفیت در یک مرحله (`Batch Copy`):
- در `AnimeSiteHelpers.kt` یک متد **`extractQualityGroups(detail: AnimeDetailResult, season: Int): List<AnimeQualityBatchGroup>`** اضافه کنید که تمام لینک‌های دانلود مستقیم (غیرپوشه‌ای) فصل انتخاب‌شده را بر اساس کیفیت (`1080p`, `1080p x265`, `720p`, `480p`, ...) گروه‌بندی کرده و بر اساس شماره قسمت (`episode`) مرتب کند (برای سایت‌هایی مثل `Anime-Ninja` که لیست `streams` دارند، گروه «همه قسمت‌ها» را بسازد).
- در **`AnimeDetailOverlay.kt`** (بلافاصله بالای لیست قسمت‌ها / زیر تب‌های فصل):
  - یک نوار برجسته و شیک **«📋 کپی یک‌جای همه قسمت‌ها (آماده ADM / 1DM / IDM)»** با `LazyRow` از چیپ‌های دکمه‌ای برای هر کیفیت نمایش دهید:
    - مثال: `[📋 همه 1080p (۱۲ قسمت)]` `[📋 همه 720p (۱۲ قسمت)]` `[📋 همه 480p (۱۲ قسمت)]`
  - با یک کلیک، تمام URLهای آن کیفیت را با `\n` در کلیپ‌بورد کپی کرده و Snackbar نمایش دهد:
    `"✅ لینک ۱۲ قسمت با کیفیت 1080p در یک مرحله کپی شد (آماده ADM / 1DM)!"`
  - در `Animex` اگر هنوز پوشه‌ها استخراج نشده بودند، یک دکمه `⚡ استخراج و کپی همه لینک‌ها` اول پوشه‌ها را استخراج و سپس کپی کند!

### ج) دکمه «📤 اشتراک‌گذاری انیمه داخل پیام‌رسان» + قفل ۱۰۰٪ سفت‌وسخت برای کاربران بدون تیک قرمز (سازگار ۱۰۰٪ با نسخه وب `v3.15.0`!)

#### پروتکل مشترک وب و اندروید (`CARDINAL_ANIME_CARD_V1`):
- پیام به عنوان پیام متنی عادی از طریق `repository.sendMessage(chatId, SendMessageRequest(messageType = "text", body = payload, ...))` ارسال می‌شود با فرمت دقیقاً یکسان با وب:
  ```
  [[CARDINAL_ANIME_CARD_V1]]{"v":1,"site_key":"animster","site_name":"انیمستر","url":"https://...","title":"...","poster":"https://...","year":"2023","rating":"7.81","genres":["اکشن","درام"],"description":"..."}[[/CARDINAL_ANIME_CARD_V1]]
  ```
- یک فایل جدید **`app/src/main/java/com/example/data/anime/AnimeShareCodec.kt`** بسازید با مدل `SharedAnimeCard` و توابع:
  - `encode(card: SharedAnimeCard): String`
  - `decodeOrNull(body: String?): SharedAnimeCard?`
  - `previewLabel(body: String?): String?` (اگر کارت انیمه بود `"🎬 انیمه: ${card.title}"` برمی‌گرداند تا در لیست چت‌ها، ریپلای‌ها و پیش‌نمایش پیام هرگز JSON خام دیده نشود!)

#### ۱) دکمه اشتراک‌گذاری + دیالوگ انتخاب چت (`AnimeSharePickerSheet.kt`):
- در **`AnimeDetailOverlay.kt`** (در نوار اکشن بالای صفحه جزئیات) و در **کارت Hero Spotlight** در `AnimeHomeScreen.kt`: دکمه واضح و جذاب **«📤 اشتراک‌گذاری»** قرار دهید.
- با کلیک روی دکمه اشتراک‌گذاری، یک **BottomSheet / Dialog انتخاب چت** باز شود:
  - لیست تمام چت‌های کاربر (پیام‌های ذخیره‌شده، چت‌های خصوصی، گروه‌ها و کانال‌هایی که کاربر مجوز ارسال دارد — به جز ربات خواندنی `@support`) را از `CardinalRepository` بخواند.
  - دارای کادر جست‌وجوی سریع بر اساس نام چت باشد.
  - با انتخاب هر چت، پیام کارت انیمه با `repository.sendMessage(chatId, ...)` ارسال شده و پیام موفقیت `✅ کارت انیمه در چت ارسال شد!` نمایش داده شود.

#### ۲) نمایش کارت سینمایی انیمه داخل حباب پیام چت (`ChatDetailScreen.kt` — داخل `MessageBubbleItem`):
- اگر `AnimeShareCodec.decodeOrNull(message.body)` مقدار غیر `null` برگرداند، به‌جای متن خام JSON، یک **کارت سینمایی زیبا (`SharedAnimeMessageCard`)** داخل حباب رندر شود شامل:
  - پوستر انیمه (با `AnimePosterImage` و زنجیره فالبک کامل!)
  - عنوان + بج امتیاز طلایی `★` (فقط اگر معتبر باشد) + سال + ژانرها + خلاصه کوتاه ۲ خطی
  - نوار پایینی کلیک‌پذیر:
    - برای کاربر دارای تیک قرمز: `▶ مشاهده جزئیات، پخش و دانلود`
    - برای کاربر بدون تیک قرمز: `👁 مشاهده اطلاعات انیمه`
  - **توجه امنیتی مهم:** روی خود کارت داخل چت، **هرگز آدرس یا نام سایت منبع نمایش داده نشود** تا کاربر بدون تیک قرمز نتواند به سایت هدایت شود!
- همچنین در لیست چت‌ها و ریپلای (`ChatListScreen` / `ReplyPreview` / `ChatPeekPreviewDialog`) از `AnimeShareCodec.previewLabel(...)` استفاده شود تا به‌جای JSON خام، تمیز بنویسد `🎬 انیمه: <عنوان>`.

#### ۳) رفتار کلیک روی کارت اشتراک‌گذاری داخل چت (اجرای ۱۰۰٪ دقیق قانون کاربر!):
- هنگام کلیک روی `SharedAnimeMessageCard` در `ChatDetailScreen.kt`:
  - وضعیت تیک قرمز کاربر فعلی را بررسی کنید (`currentUser.isPremiumRed || currentUser.canAccessAnimeHome` — و در صورت نیاز از `repo.getAnimeAccess()` تازه‌سازی شود).
  - **حالت ۱ — گیرنده دارای تیک قرمز است:**
    - کاربر را به بخش انیمه (`AnimeDetailOverlay`) هدایت کنید و صفحه جزئیات کامل آن انیمه (با اسم، عکس، اطلاعات، تمام لینک‌های دانلود، کپی یک‌جا، پخش آنلاین و پسندیدن) باز شود! (یک راه تمیز: ذخیره `pendingSharedAnimeCard` در یک شیء یا `SavedStateHandle` هنگام `navController.navigate("anime_home")` تا `AnimeHomeScreen` بلافاصله `viewModel.openDetail(...)` را روی همان انیمه باز کند!).
  - **حالت ۲ — گیرنده تیک قرمز ندارد (قفل ۱۰۰٪ سفت‌وسخت!):**
    - یک صفحه/مدال پیش‌نمایش اختصاصی (**`LockedSharedAnimePreviewDialog`**) باز شود که **فقط و فقط** موارد زیر را نشان دهد:
      - ✅ **عکس (پوستر)**
      - ✅ **اسم انیمه**
      - ✅ **اطلاعات (امتیاز، سال، ژانرها و خلاصه داستان)**
    - و **به‌طور ۱۰۰٪ و مطلق پنهان و غیرفعال باشند:**
      - 🚫 **هیچ لینک دانلودی** (هیچ درخواستی به سایت منبع برای استخراج لینک زده نشود!)
      - 🚫 **هیچ لینک پخش آنلاینی**
      - 🚫 **هیچ دکمه/لینک هدایت به سایت منبع** (حتی نام دامنه و URL سایت نمایش داده نشود!)
      - 🚫 **هیچ دکمه پسندیدن / نشان‌کردن (Bookmark / Like)**!
    - در پایین اطلاعات، فقط یک کارت قفل زیبا نمایش داده شود: *«🔒 لینک‌های دانلود، پخش آنلاین و ذخیره‌سازی ویژه اعضای دارای تیک قرمز است»* همراه با دکمه ارتباط با پشتیبانی `@support`.

---

## ۷. بازطراحی سینمایی و کاربرپسند دیزاین بخش «خانه (انیمه)» (`AnimeHomeScreen.kt` + `AnimeDetailOverlay.kt`)

لطفاً ظاهر بخش خانه را به یک تجربه مدرن، تمیز، خوانا و پرانرژی (در عین حال فوق‌العاده سبک و سازگار با `CardinalApplication.effectiveLowRam` / `effectiveUltraLowEnd`) ارتقا دهید:
1. **هدر و نوار ابزار مدرن‌تر و خلوت‌تر:**
   - هدر با پس‌زمینه گرادیان لطیف یاقوتی، نمایشگر شیک اشتراک تیک قرمز به‌صورت قرص (Pill) رنگی، تب‌های مدرن سگمنتی (`✨ مرور` | `❤️ علاقه‌مندی‌ها` با نشانگر عدد)، و کادر جست‌وجوی گرد و تمیز با سوییچ جمع‌وجور «همه سایت‌ها».
2. **چیپ‌های انتخاب سایت و ژانر مدرن:**
   - چیپ فعال با گرادیان یاقوتی-قرمز (`PremiumRedStart -> PremiumRedEnd`)، تایپوگرافی بولد و فاصله‌گذاری متوازن.
3. **Hero Spotlight سینمایی بهبودیافته:**
   - کاور تیز با قاب ظریف، گرادیان خوانا روی پس‌زمینه، بج امتیاز طلایی `★` معتبر، دکمه اصلی **«▶ تماشا و دانلود»** + دکمه **«📤 اشتراک‌گذاری»** + دکمه **«❤️»**.
4. **کارت‌های انیمه با نسبت سینمایی `2:3` و سلسله‌مراتب تمیز:**
   - گوشه‌های گرد `16.dp`، اسکریم گرادیان پایین عکس برای خوانایی، بج امتیاز طلایی خوانا در بالا-چپ (فقط امتیاز معتبر!)، دکمه ❤️ شیشه‌ای در بالا-راست، عنوان ۲ خطی تمیز و متادیتای خلوت بدون شلوغی.
5. **اسکلتون لودینگ (Shimmer Placeholder):**
   - به‌جای صفحه خالی یا فقط یک Spinner ساده، هنگام بارگذاری لیست، کارت‌های اسکلتون با نسبت `2:3` نمایش داده شوند (در حالت `effectiveUltraLowEnd` بدون انیمیشن سنگین).
6. **صفحه جزئیات (`AnimeDetailOverlay.kt`) بازطراحی‌شده:**
   - بنر پس‌زمینه با گرادیان سینمایی، پوستر سایه‌دار، نوار اکشن سریع منظم (`▶ پخش` | `📤 اشتراک` | `❤️ علاقه‌مندی` | `↻ تازه‌سازی`)، نوار برجسته **«📋 کپی یک‌جای لینک‌های یک کیفیت»**، و کارت‌های قسمت مرتب با نام واقعی پوشه‌ها و دکمه‌های رنگی واضح برای «دانلود مستقیم»، «پخش آنلاین» و «کپی لینک».

---

## ۸. تست‌ها و تایید نهایی (الزامی)
1. در Unit Test جدید `app/src/test/java/com/example/data/anime/AnimeHubV47Test.kt` موارد زیر را تست کنید:
   - `parseF2mtvDetail` روی HTML واقعی دارای `.download-list` و `a[download]` لینک‌های دانلود و پخش مستقیم را استخراج کند.
   - `parseAnimexDetail` نام واقعی پوشه (مثل `1080 x265`) را از `?dir=...` در `label` نمایش دهد (نه صرفاً `پوشه فایل‌های کیفیت HD`).
   - `parseAnimsterList` برای JSON با `"rate": null, "imdb": [], "post_meta": [{"mal_rating": "7.81"}]` امتیاز `"7.81"` برگرداند و برای `"mal_rating": null` مقدار `""` (هرگز `"null"` یا `"[]"` نباشد!).
   - `posterFallbackChain("https://www.anime-ninja.com/media/p/aHR0cHM6Ly9zNC5hbmlsaXN0LmNvL2ZpbGUvYW5pbGlzdGNkbi9tZWRpYS9hbmltZS9jb3Zlci9sYXJnZS9ieDIxLUVMU1l4M3lNUGNLTS5qcGc.webp")` به ترتیب دقیق: ۱) آدرس اصلی `anime-ninja.com/media/...`، ۲) `i0.wp.com`، ۳) `i1.wp.com`، ۴) `i2.wp.com`، ۵) `s4.anilist.co` را برگرداند.
   - `extractQualityGroups` لینک‌های یک کیفیت را مرتب بر اساس شماره قسمت گروه‌بندی کند.
   - `AnimeShareCodec.encode` و `decodeOrNull` و `previewLabel` دقیقاً با فرمت وب `[[CARDINAL_ANIME_CARD_V1]]...[[/CARDINAL_ANIME_CARD_V1]]` هم‌خوان باشند.
2. اجرا و پاس کامل:
   - `./gradlew testDebugUnitTest`
   - `./gradlew assembleDebug`
3. کامیت تمیز تمام تغییرات با پیام:
   `feat(anime): fix F2MTV/Animex/Animster/Anime-Ninja, add batch copy, chat share card with red-badge lock & UI redesign (v4.7.0)`
