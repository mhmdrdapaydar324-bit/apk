# پرامپت جامع آپدیت اپلیکیشن اندروید کاردینال — نسخه `v4.8.2` (`versionCode = 482`)

> **مبنای سورس:** ریپوزیتوری `https://github.com/mhmdrdapaydar324-bit/apk` روی کامیت فعلی `8880f93` (`v4.8.1`, `versionCode = 481`).
> **الزام ثابت کاربری (مهم):** در هیچ جای رابط کاربری (UI) عباراتی که بگویند استخراج یا کش در گوشی/دستگاه کاربر انجام می‌شود یا به فشار روی هاست اشاره کنند (مثل «استخراج در گوشی»، «استخراج روی گوشی»، «روی دستگاه شما»، «۰٪ فشار روی هاست») نمایش ندهید.

---

## فهرست ۷ اصلاح قطعی در نسخه `v4.8.2`

1. **`🔥 Animex`:** تفکیک دقیق کیفیت‌ها (عدم قاطی شدن `1080p x265` / `720p x265` / `480p`)، حذف کامل تکراری آمدن هر کیفیت (۲ بار آمدن پوشه‌ها)، و **عدم استخراج لینک پخش آنلاین جداگانه** (`streams = emptyList()`) چون لینک‌های دانلود مستقیم خودشان دکمه پخش آنلاین داخلی دارند.
2. **`⚡ AnimeNub`:** حذف مطلق URLهای مانگا/مانهوا (`/manga/...`, `/manhwa/...`, `/manhua/...`, `/comic/...`, `/novel/...`, `/webtoon/...`) از تمام لیست‌ها، ژانرها و نتایج جست‌وجو (مانند `https://animenub.ir/manga/revenge-of-the-iron-blooded-sword-hound-manhwa`).
3. **`HomeScreen` (صفحه اصلی پیام‌رسان):** وقتی کاربر در بالاترین نقطه لیست چت‌ها قرار دارد و پیام جدیدی چتی را به بالای لیست منتقل می‌کند، لیست به‌صورت خودکار در بالا ثابت بماند (`scrollToItem(0, 0)`) و چت جدید بلافاصله بدون نیاز به اسکرول دستی دیده شود؛ در حالی که اگر کاربر به پایین اسکرول کرده باشد، مزاحم موقعیت اسکرول او نشود.
4. **`💎 HexDL`:** رفع مشکل هدایت شدن فایل‌های دانلود به لینک دیگر و عدم دانلود در اپلیکیشن (`Referer` + ریدایرکت‌گیر HTML/JS/Meta-Refresh + بازیابی خودکار `POST /account-api/v1/access/{postId}/`)، رفع نمایش ندادن **حجم فایل‌ها** (`extractSize` با ممیز فارسی و کانتینرهای جدید `hexbox`), و رفع خطای **پخش آنلاین** با استفاده از API رسمی `/wp-json/hexpro/v1/cinema-player/v1/{postId}/playback` و/یا پخش مستقیم لینک ویدیو در ExoPlayer داخلی با هدر `Referer`.
5. **`🌟 Animster`:** رفع کامل باگ نمایش «نسخه سینمایی / کامل» در بالای همه سریال‌های انیمستر (علت: `JSONObject.optString(...)` برای مقدار `null` در JSON رشته `"null"` برمی‌گرداند و لینک جعلی `https://animster.com/null` با `episode = 0` می‌ساخت).
6. **بسیار مهم — کارت اشتراک‌گذاری انیمه (خلاصه داستان و ژانر کامل برای همه ۷ سایت):**
   - رفع ارسال `genres = emptyList()` و `description = item.meta` هنگام اشتراک‌گذاری از روی بنر/کارت صفحه اصلی (`AnimeHomeScreen.kt`) با **غنی‌سازی خودکار (`enrichShareCard`)** داخل `AnimeSharePickerSheet`.
   - اصلاح سلکتورهای واقعی `description` و `genres` در پارسرهای جزئیات همه ۷ سایت (به‌ویژه `AnimeNub` که `.post_story` و `.post_genre` دارد، `HexDL` که `.hc-genres` و `.hc-desc-box` دارد، `Anime-Ninja` که `<button class="arc-genre">` دارد، و `Animex` که `.contenctpost` و JSON-LD دارد).
7. **آپدیت نسخه و تست واحد:** افزایش به `versionCode = 482` / `versionName = "4.8.2"` و افزودن/به‌روزرسانی تست‌های واحد برای تمام موارد بالا.

---

## تغییرات دقیق فایل‌به‌فایل

### فایل ۱: `app/build.gradle.kts`
- مقدار `versionCode` را از `481` به `482` و `versionName` را از `"4.8.1"` به `"4.8.2"` تغییر دهید.

---

### فایل ۲: `app/src/main/java/com/example/data/anime/AnimeSiteHelpers.kt`

1. **افزودن تابع کانونیکال‌سازی URLهای Animex (`canonicalAnimexKey`) و اصلاح `unwrapAnimexRedirect`** (حدود خط `340`):
   - لینک‌های `animexstream.top/api/redirect?url=...` پارامتر `?dir=` را **دوبار URL-encode** می‌کنند (`%252F`, `%2B`) در حالی که لینک مستقیم دانلود کنارش یک‌بار encode با `+` است. برای همین `seenDirUrls.add(unwrapped)` هر پوشه کیفیت را **۲ بار** اضافه می‌کرد!
   - `unwrapAnimexRedirect` را طوری اصلاح کنید که بعد از گرفتن `url` از query parameter، تا ۲ بار در صورت وجود `%25` آن را `URLDecoder.decode` کند؛ و این هلپر جدید را اضافه کنید:
   ```kotlin
   fun canonicalAnimexKey(rawUrl: String): String {
     var dec = unwrapAnimexRedirect(rawUrl).trim()
     if (dec.isBlank()) return ""
     repeat(3) {
       val next = runCatching { URLDecoder.decode(dec.replace("+", " "), "UTF-8") }.getOrDefault(dec)
       if (next == dec) return@repeat
       dec = next
     }
     return dec.replace(Regex("\\s+"), " ").trimEnd('/').trim().lowercase()
   }

   fun decodeHtmlEntitiesInUrl(rawUrl: String): String {
     return rawUrl.trim()
       .replace("&#038;", "&", ignoreCase = true)
       .replace("&#38;", "&", ignoreCase = true)
       .replace("&amp;", "&", ignoreCase = true)
       .replace("&#x2F;", "/", ignoreCase = true)
       .replace("&#47;", "/", ignoreCase = true)
   }

   fun isBlockedAnimenubUrl(rawUrl: String): Boolean {
     if (rawUrl.isBlank()) return false
     val path = runCatching { Uri.parse(rawUrl).path.orEmpty().lowercase() }.getOrDefault(rawUrl.lowercase())
     return Regex("""^/(?:manga|manhwa|manhua|comic|comics|novel|webtoon)(?:/|$)""", RegexOption.IGNORE_CASE).containsMatchIn(path) ||
       Regex("""/(?:manga|manhwa|manhua|comic|comics|novel|webtoon)/""", RegexOption.IGNORE_CASE).containsMatchIn(path)
   }
   ```

2. **تقویت `SIZE_RE` و `extractSize`** (حدود خط `421` و `474`) برای شناسایی ممیز فارسی (`٫`)، کاما، و واحدهای کوتاه فارسی (`گیگ` / `مگ` / `کیلوبایت`):
   ```kotlin
   private val SIZE_RE = Regex(
     """(\d+(?:[.,٫]\d+)?)\s*(GB|MB|KB|گیگابایت|مگابایت|کیلوبایت|گیگ|مگ)(?:\b|(?=\s|$|[)\]|•\-،]))""",
     RegexOption.IGNORE_CASE,
   )

   fun extractSize(raw: String): String {
     val s = normalizePersianDigits(raw).replace('٫', '.').replace(',', '.')
     val m = SIZE_RE.find(s) ?: return ""
     val num = m.groupValues[1]
     val unit = when (m.groupValues[2].lowercase()) {
       "گیگابایت", "گیگ", "gb" -> "GB"
       "کیلوبایت", "kb" -> "KB"
       else -> "MB"
     }
     return "$num $unit"
   }
   ```

---

### فایل ۳: `app/src/main/java/com/example/data/anime/OnDeviceAnimeParsers.kt`

#### ۳.۱. افزودن هلپر تشخیص توضیحات عمومی/تبلیغاتی (بالای کلاس، نزدیک `cleanJsonStr`):
```kotlin
private fun isGenericSiteDescription(desc: String, title: String): Boolean {
  val d = desc.trim()
  if (d.length < 18) return true
  if (title.isNotBlank() && d.equals(title.trim(), ignoreCase = true)) return true
  if (Regex("""^(?:انیمه\s*نینجا|انیمه\s*ناب|انیمکس|هکس\s*دانلود)\s*[|–—-]\s*تماشای\s*آنلاین""", RegexOption.IGNORE_CASE).containsMatchIn(d)) return true
  if (Regex("""^دانلود\s+(?:انیمه|سریال|فیلم)\s+[^.،!؟]{2,60}$""").matches(d) && d.length < 55) return true
  return false
}
```

#### ۳.۲. رفع کامل باگ `🌟 Animster` («نسخه سینمایی / کامل» جعلی روی سریال‌ها) در `parseAnimsterDetail` (حدود خطوط `645–735`):
- **علت دقیق:** در خطوط `673–705` از `post.optString("online_link_1080")` و `post.optString("link")` استفاده شده بود که برای JSON `null` مقدار `"null"` برمی‌گرداند و لینک جعلی `https://animster.com/null` با `episode = 0` می‌ساخت!
- **اصلاح الزامی:**
  1. یک هلپر `isValidAnimsterMediaUrl(raw: String): Boolean` داخل `parseAnimsterDetail` تعریف کنید:
     ```kotlin
     fun isValidAnimsterMediaUrl(raw: String): Boolean {
       val s = raw.trim()
       if (s.isBlank()) return false
       if (s.equals("null", true) || s.equals("undefined", true) || s.equals("none", true) || s == "#" || s.startsWith("javascript:", true)) return false
       if (s.endsWith("/null", true) || s.endsWith("/null/", true)) return false
       return s.startsWith("http://", true) || s.startsWith("https://", true) || s.startsWith("//") ||
         (s.startsWith("/") && s.length > 5 && VIDEO_EXT_RE.containsMatchIn(s))
     }
     ```
  2. بررسی کنید آیا اثر دارای قسمت‌های سریالی است: `val hasSeriesEpisodes = downloads.any { it.episode > 0 } || streams.any { it.episode > 0 }`.
  3. در کل بخش فیلم سینمایی (`film_dl`, `filmOnlineCandidates`, `directMovieLink`):
     - **همه** `post.optString(...)`ها را با `cleanJsonStr(post, ...)` جایگزین کنید (`online_link_1080`, `online_link_720`, `online_link_480`, `online_link_film`, `link`, `mal_status`).
     - هر لینک را قبل از `resolveUrl` با `isValidAnimsterMediaUrl(raw)` چک کنید و بعد از `resolveUrl` هم مطمئن شوید به `/null` ختم نمی‌شود.
     - اگر `hasSeriesEpisodes == true` بود و لینک سینمایی یک فایل مستقیم ویدیویی معتبر (`VIDEO_EXT_RE.containsMatchIn(fixed)`) نیست، آن را به کل رد کنید تا هرگز ردیف `episode = 0` («نسخه سینمایی / کامل») در بالای سریال‌های Animster ظاهر نشود!
  4. در استخراج `desc` (خط `509`) نیز از `cleanJsonStr` برای `summery`, `description`, `en_summery` استفاده کنید تا اگر `summery` خالی بود، `description` یا `en_summery` پر شود و هیچ‌وقت `"null"` نشود.

#### ۳.۳. رفع کامل باگ `🔥 Animex` (تفکیک دقیق کیفیت‌ها + حذف تکرار ۲باری کیفیت‌ها + عدم استخراج لینک پخش آنلاین جداگانه) در `parseAnimexDetail` و `parseAnimexDirectory` (خطوط `845–1030`):
1. **در `parseAnimexDetail`:**
   - **استخراج کامل `description` و `genres`:**
     - `description`: اول متن `.contenctpost p, .contenctpost`، بعد `og:description` / `meta[name=description]`، و به عنوان fallback از JSON-LD (`script[type="application/ld+json"]` کلید `"description"`) — طولانی‌ترین متن غیرعمومی انتخاب شود.
     - `genres`: اول `span.timeradif a[href*="/genrea/"], .sectiontwo a[href*="/genrea/"], article header a[href*="/genrea/"]`، و اگر خالی بود از آرایه `"genre"` در JSON-LD.
   - **عدم استخراج لینک‌های پخش آنلاین جداگانه و حذف ۱۰۰٪ تکرار کیفیت‌ها:**
     - `streams` برای Animex **همیشه `emptyList()`** باشد! هیچ `AnimeStreamLink` برای `animexstream.top` یا فایل‌های مستقیم Animex نسازید (ردیف‌های دانلود مستقیم در `AnimeDetailOverlay` خودشان دکمه پخش آنلاین داخلی دارند).
     - دوپاسه روی `doc.select("a[href]")` اسکن کنید:
       - **پاس اول:** فقط لینک‌های مستقیم (که `animexstream.top` نیستند — یعنی دکمه‌های «دانلود» واقعی مثل `https://rdl1.whispersunderthemoon.cloud/?dir=...`).
       - **پاس دوم:** فقط در صورتی که یک پوشه `?dir=` صرفاً داخل `animexstream.top/api/redirect?url=...` وجود داشت و در پاس اول ثبت نشده بود، آن را با `unwrapAnimexRedirect` باز کنید.
     - کلید یکتا را با **`AnimeSiteHelpers.canonicalAnimexKey(unwrapped)`** در `seenCanon: HashSet<String>` چک کنید (این کار تکراری آمدن هر کیفیت به‌خاطر تفاوت `+` و `%2B` و `%252F` را **۱۰۰٪ ریشه‌کن می‌کند**!).
   - **رفع قاطی شدن کیفیت‌ها (Critical!):**
     - **هرگز** `boxEl.text()` (که شامل همه `<li>`‌های کیفیت‌های دیگر است!) را وارد محاسبه کیفیت نکنید!
     - فقط از **`rowEl = a.closest("li.dlitems, li, tr, .dl-row") ?: a.parent()`** و **آخرین سگمنت پارامتر `?dir=...`** (مثلاً `"1080 x265"`, `"720 x265"`, `"480"`) استفاده کنید:
       ```kotlin
       val rawDirParam = AnimeSiteHelpers.decodeHtmlEntitiesInUrl(unwrapped)
       val folderTail = runCatching {
         var dp = Uri.parse(rawDirParam).getQueryParameter("dir").orEmpty()
         if (dp.contains("%")) dp = runCatching { URLDecoder.decode(dp.replace("+", " "), "UTF-8") }.getOrDefault(dp)
         dp.split('/').map { it.trim() }.filter { it.isNotBlank() }.lastOrNull().orEmpty()
       }.getOrDefault("")
       val rowText = rowEl?.text().orEmpty()
       val baseQ = AnimeSiteHelpers.extractQuality(folderTail, fallback = "")
         .ifBlank { AnimeSiteHelpers.extractQuality(rowText, fallback = "") }
         .ifBlank { AnimeSiteHelpers.extractQuality(decodedDir, fallback = "HD") }
       val codecSource = folderTail.ifBlank { rowText }
       val tags = extractCodecAndReleaseTags(codecSource)
       val fullQ = when {
         tags.contains("x265") && !baseQ.contains("x265", true) -> "$baseQ x265"
         tags.contains("10bit") && !baseQ.contains("10bit", true) && !tags.contains("x265") -> "$baseQ 10bit"
         else -> baseQ
       }
       ```
     - با این کد، کیفیت‌های `1080p x265`, `720p x265`, `480p` کاملاً جدا و هر کدام دقیقاً **یک بار** ثبت می‌شوند!
2. **در `parseAnimexDirectory` (خط `963`):**
   - `seen` را با `AnimeSiteHelpers.canonicalAnimexKey(resolved)` چک کنید تا هیچ فایلی تکراری نشود.
   - برای کیفیت هر فایل `.mkv`/`.mp4` اول از نام فایل (`decodedFile`)، و اگر در نام فایل نبود از آخرین سگمنت `?dir=` (`folderTail`) / `fallbackQuality` بخوانید و `x265`/`10bit` را فقط از خود نام فایل + `folderTail`/`fallbackQuality` تشخیص دهید تا دو کیفیت هرگز با هم مخلوط نشوند.

#### ۳.۴. حذف مطلق `/manga/` در `⚡ AnimeNub` و اصلاح `description` و `genres` در `parseGenericWpList`, `parseList`, `parseAnimenubDetail`:
1. **در `parseGenericWpList` (خط `2204`):**
   - به `skipSegments` موارد زیر را اضافه کنید: `"/manga"`, `"/manhwa"`, `"/manhua"`, `"/comic"`, `"/comics"`, `"/novel"`, `"/webtoon"`.
   - همچنین برای `site.siteKey.equals("animenub", ignoreCase = true)` قبل از `seen.add(href)` چک کنید: `if (AnimeSiteHelpers.isBlockedAnimenubUrl(href)) continue`.
2. **در `parseList` (خط `165`):**
   - در انتهای `parseList` وقتی `site.siteKey.equals("animenub", ignoreCase = true)`: خروجی را فیلتر کنید:
     `result.copy(items = result.items.filterNot { AnimeSiteHelpers.isBlockedAnimenubUrl(it.url) })`.
   - در `parseWpJsonList` (خط `2119`) نیز در صورت `animenub` همین فیلتر را اعمال کنید.
3. **در `parseAnimenubDetail` (خط `2001`):**
   - **خلاصه داستان (`description`):** انیمه‌ناب `og:description` ندارد و `meta[name="description"]` فقط اسم انیمه است! اول از `.post_story p, .post_story, .story p, .synopsis` بخوانید و فقط اگر خالی بود از `meta[property="og:description"], meta[name="description"]` (مشروط به `!isGenericSiteDescription(...)`) استفاده کنید!
   - **ژانرها (`genres`):** اول از `.post_genre a[href*="/genre/"], .post-header a[href*="/genre/"]` بخوانید (ژانرهای خود اثر!) و فقط اگر خالی بود از `a[href*="/genre/"]`هایی که خارج از `header, nav, footer, aside, .sidebar, .menu` هستند بخوانید (تا ۴۰ ژانر منوی ناوبری سایت دیگر برای یک انیمه ثبت نشود!).

#### ۳.۵. اصلاح `🥷 Anime-Ninja` برای `genres` و `description` در `parseAnimeNinjaDetail` (خط `307`):
- **ژانرها (`genres`):** انیمه‌نینجا ژانرها را در `<div class="arc-genre-list"><button class="arc-genre">...</button></div>` رندر می‌کند (نه `<a href="/genre/">`)!
  ```kotlin
  val ninjaSkipGenres = setOf("ترند", "ترند شده", "تازه‌ها", "معروف", "معروف‌ها", "قسمت جدید", "صفحه اصلی", "انیمه", "سریال", "سینمایی", "ژانرها", "ژانر")
  val genres = doc.select(".arc-genre-list .arc-genre, button.arc-genre, .arc-genre, a[href*=\"/genre/\"]")
    .filter { it.closest("header, nav, footer") == null }
    .map { it.text().trim() }
    .filter { it.length in 2..28 && it !in ninjaSkipGenres }
    .distinct()
    .take(10)
  ```
- **خلاصه داستان (`description`):**
  - اول `meta[name="description"], meta[property="og:description"]` را چک کنید؛ اگر `isGenericSiteDescription(metaDesc, title)` بود، از پاراگراف‌های `.arc-panel article p, article p, [class*=synopsis], [class*=description], main p` (تا ۳ پاراگراف غیرعمومی با طول ≥ ۲۵) جمع‌آوری کنید.

#### ۳.۶. اصلاح `💎 HexDL` برای حجم فایل‌ها، ژانرها، خلاصه داستان، و لینک‌های تمیز در `parseHexdlDetail` (خط `1710`):
1. **ژانرها (`genres`):** HexDL از `/genre-series/` و `/genre-movies/` داخل `.hc-genres` استفاده می‌کند (نه `/genre/`)!
   ```kotlin
   val hexGenreEls = doc.select(".hc-genres a, .hc-genres-box a, .hc-info-box a[href*=\"/genre-series/\"], .hc-info-box a[href*=\"/genre-movies/\"]")
     .ifEmpty {
       doc.select("a[href*=\"/genre-series/\"], a[href*=\"/genre-movies/\"], a[href*=\"/genre/\"]")
         .filter { it.closest("header, nav, footer, aside, .sidebar, .menu, .hc-mega-menu, [class*=menu], [class*=nav]") == null }
     }
   val genres = hexGenreEls.map { it.text().trim() }.filter { it.length in 2..28 }.distinct().take(10)
   ```
2. **خلاصه داستان (`description`):**
   - اول `.hc-desc-box p, .hc-desc-box` (پس از حذف دکمه‌های `button, .hc-read-more, .hc-sheet-more` از روی کلون و پاک کردن `…` انتهایی) و مقایسه با `meta[property="og:description"], meta[name="description"]` — هر کدام کامل‌تر و غیرعمومی‌تر بود انتخاب شود.
3. **پاکسازی HTML entities در همه لینک‌ها (`decodeHtmlEntitiesInUrl`):**
   - تمام `a.attr("href")`ها در هر دو Pass با `AnimeSiteHelpers.decodeHtmlEntitiesInUrl(...)` تمیز شوند تا `&#038;` هرگز در URLهای `/player/` یا دانلود نماند.
4. **استخراج دقیق حجم فایل‌ها (`size`):**
   - در Pass 1 به جای `a.closest("li, tr, .dl-item, .dl-row")`, کانتینر گسترده‌ی قالب جدید `hexpro`/`hexbox` را بگیرید:
     ```kotlin
     val row = a.closest("li, tr, .dl-item, .dl-row, .hexbox-row, .hexbox-quality, .hexbox-card, [class*=quality], [class*=dl-], [class*=episode]") ?: a.parent()
     val parentBox = row?.parent()?.takeIf { p -> p.select("a[href]").count { VIDEO_EXT_RE.containsMatchIn(it.attr("href")) } <= 2 }
     val size = AnimeSiteHelpers.extractSize(a.attr("data-size"))
       .ifBlank { AnimeSiteHelpers.extractSize(a.attr("title")) }
       .ifBlank { AnimeSiteHelpers.extractSize(a.text()) }
       .ifBlank { AnimeSiteHelpers.extractSize(row?.text().orEmpty()) }
       .ifBlank { AnimeSiteHelpers.extractSize(parentBox?.text().orEmpty()) }
       .ifBlank { AnimeSiteHelpers.extractSize(headerCtx) }
     ```
   - همچنین در Pass 1 اگر لینکی `VIDEO_EXT_RE` نداشت ولی داخل `#download-box` / `.hexbox` / `.hc-download-area` قرار داشت و `a.hasAttr("download")` یا hrefش شامل `/dl/`, `/download/`, `dl.hexdl`, `s\d+.hexdl`, یا متن «دانلود» همراه با کیفیت (`1080`/`720`/`480`) بود (و `/player/` یا `.apk` یا تریلر یا `#` نبود)، آن را نیز به عنوان `AnimeDownloadLink` ثبت کنید.

#### ۳.۷. بهبود `description` و `genres` در `parseF2mtvDetail` و `parseZardfilmDetail`:
- در هر دو پارسر:
  - `genres`: فیلتر کردن لینک‌های داخل `header, nav, footer, aside, .sidebar, .menu` تا فقط ژانرهای خود اثر ثبت شوند.
  - `description`: اگر `og:description` خالی یا `isGenericSiteDescription(...)` بود، از `.entry-content p, .story p, .story, .plot, .synopsis` بخوانید.

---

### فایل ۴: `app/src/main/java/com/example/data/anime/OnDeviceAnimeEngine.kt`

1. **توقف ساخت `AnimeStreamLink` تکراری برای Animex در `fetchDetail` (خطوط `574–615`):**
   - بعد از استخراج پوشه‌های `?dir=` در `fetchDetail`:
     - پوشه‌هایی که با موفقیت استخراج شدند (`expandedFolderKeys: Set<String>`) را از `downloads` حذف کنید (با مقایسه `AnimeSiteHelpers.canonicalAnimexKey`).
     - فایل‌های استخراج‌شده را با کلید یکتای `AnimeSiteHelpers.canonicalAnimexKey(it.url)` ادغام کنید (`distinctBy`).
     - **بلاک ساخت `extraStreams` برای Animex (خطوط `591–604`) را کلاً حذف کنید** و `streams = emptyList()` بگذارید تا هیچ لینک پخش آنلاین اضافی برای Animex تولید نشود!
2. **افزودن بازگشایی خودکار باکس دانلود HexDL (`POST /account-api/v1/access/{postId}/`) در `fetchDetail`:**
   - در `fetchDetail` وقتی `site.siteKey.equals("hexdl", ignoreCase = true)`:
     - اگر در HTML اولیه `downloads.isEmpty()` بود و در HTML ویژگی `data-post-id="(\d+)"` پیدا شد:
       - با `OkHttp` (اینترنت مستقیم ایرانِ گوشی کاربر) یک درخواست `POST https://hexdl.com/account-api/v1/access/$postId/?hex_access_request=${System.currentTimeMillis()}` با هدرهای:
         - `Accept: application/json`
         - `X-HexPro-Access-Check: 4`
         - `Referer: $url`
         - `Origin: https://hexdl.com`
         - بدنه خالی (`"".toRequestBody(null)`)
       - بفرستید؛ اگر پاسخ JSON شامل `allowed == true` و فیلد `download_html` غیرخالی بود، آن `download_html` را به انتهای HTML صفحه اضافه کرده و دوباره `OnDeviceAnimeParsers.parseDetail(site, url, combinedHtml)` را صدا بزنید!
3. **افزودن Resolver رسمی پخش آنلاین HexDL (`resolveHexdlPlayback`) برای پخش بدون خطا در ExoPlayer داخلی:**
   - بر اساس سورس واقعی `host.js.min.js` سایت HexDL:
   ```kotlin
   data class ResolvedHexdlPlayback(
     val streamUrl: String,
     val subtitleUrl: String = "",
     val referer: String = "https://hexdl.com/",
     val isGeoBlocked: Boolean = false,
   )

   suspend fun resolveHexdlPlayback(
     playerUrl: String,
     pageUrl: String,
   ): ResolvedHexdlPlayback? = withContext(Dispatchers.IO) {
     val cleanUrl = AnimeSiteHelpers.decodeHtmlEntitiesInUrl(playerUrl)
     val m = Regex("""/player/(\d+)""", RegexOption.IGNORE_CASE).find(cleanUrl) ?: return@withContext null
     val postId = m.groupValues[1]
     val uri = runCatching { Uri.parse(cleanUrl) }.getOrNull()
     val season = uri?.getQueryParameter("season")?.toIntOrNull() ?: 0
     val episode = uri?.getQueryParameter("episode")?.toIntOrNull() ?: 0
     val variant = uri?.getQueryParameter("variant")?.takeIf { it.isNotBlank() } ?: "auto"
     val ref = pageUrl.ifBlank { "https://hexdl.com/" }

     // Step 1 (optional): fetch fresh guest REST nonce if site requires it
     val nonce = runCatching {
       val nReq = Request.Builder()
         .url("https://hexdl.com/wp-admin/admin-ajax.php?action=hexpro_cinema_rest_nonce")
         .header("User-Agent", BROWSER_UA)
         .header("Accept", "application/json")
         .header("Referer", ref)
         .build()
       client.newCall(nReq).execute().use { r ->
         val body = r.body?.string().orEmpty()
         runCatching {
           val j = org.json.JSONObject(body)
           j.optString("nonce").ifBlank { j.optJSONObject("data")?.optString("nonce").orEmpty() }
         }.getOrDefault("")
       }
     }.getOrDefault("")

     // Step 2: official cinema-player playback endpoint (same endpoint HexDL uses for native VLC playback!)
     val payload = org.json.JSONObject().apply {
       put("season", season)
       put("episode", episode)
       put("variant", variant)
       put("release_id", "")
     }.toString()

     val reqBuilder = Request.Builder()
       .url("https://hexdl.com/wp-json/hexpro/v1/cinema-player/v1/$postId/playback")
       .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
       .header("User-Agent", BROWSER_UA)
       .header("Accept", "application/json")
       .header("Referer", ref)
       .header("Origin", "https://hexdl.com")
       .header("X-HexDL-iOS-VLC", "1")
       .header("Cache-Control", "no-store")
     if (nonce.isNotBlank() && !nonce.equals("null", true)) {
       reqBuilder.header("X-WP-Nonce", nonce)
     }

     runCatching {
       client.newCall(reqBuilder.build()).execute().use { res ->
         val body = res.body?.string().orEmpty()
         if (res.code == 403 && (body.contains("فیلترشکن") || body.contains("outside_iran", true))) {
           return@withContext ResolvedHexdlPlayback(streamUrl = "", isGeoBlocked = true)
         }
         if (!res.isSuccessful || body.isBlank()) return@withContext null
         val json = org.json.JSONObject(body)
         val playerObj = json.optJSONObject("player") ?: json.optJSONObject("data")?.optJSONObject("player") ?: return@withContext null

         val candidates = mutableListOf<Pair<Int, String>>()
         fun collectSource(obj: org.json.JSONObject?) {
           if (obj == null) return
           val u = obj.optString("url").trim()
           if (u.startsWith("http", true) && !u.equals("null", true)) {
             val h = obj.optInt("height", 0)
             candidates.add(h to u)
           }
         }
         val sources = playerObj.optJSONArray("sources")
         if (sources != null) for (i in 0 until sources.length()) collectSource(sources.optJSONObject(i))
         val fallbacks = playerObj.optJSONArray("fallback_sources")
         if (fallbacks != null) for (i in 0 until fallbacks.length()) collectSource(fallbacks.optJSONObject(i))
         collectSource(playerObj.optJSONObject("primary"))

         // Prefer HLS (.m3u8) or highest compatible MP4/MKV
         val best = candidates.firstOrNull { it.second.contains(".m3u8", true) }?.second
           ?: candidates.sortedByDescending { it.first }.firstOrNull()?.second
           ?: return@withContext null

         var subUrl = ""
         val tracks = playerObj.optJSONArray("subtitles") ?: playerObj.optJSONArray("tracks")
         if (tracks != null) {
           for (i in 0 until tracks.length()) {
             val t = tracks.optJSONObject(i) ?: continue
             val u = t.optString("url").ifBlank { t.optString("src") }.trim()
             if (u.startsWith("http", true)) {
               subUrl = u
               break
             }
           }
         }
         ResolvedHexdlPlayback(streamUrl = best, subtitleUrl = subUrl, referer = ref, isGeoBlocked = false)
       }
     }.getOrNull()
   }
   ```

---

### فایل ۵: `app/src/main/java/com/example/data/media/HtmlVideoUrlResolver.kt` و `CardinalDownloadManager.kt`

این بخش علت اصلی «دانلود نشدن فایل‌های HexDL در اپ و هدایت شدن به لینک دیگر» را به‌طور کامل حل می‌کند:

1. **در `HtmlVideoUrlResolver.kt` (`extractDirectVideoUrl`, خط `77`):**
   - علاوه بر `<source>`, `<video>`, `og:video`, و `DIRECT_MEDIA_REGEX`، الگوهای ریدایرکت‌کننده صفحه‌های دانلود ایرانی را هم اضافه کنید:
     - `<meta http-equiv="refresh" content="...;url=...">`
     - `window.location(.href|.replace|.assign)` به یک URL معتبر (غیر از صفحه اصلی سایت/لاگین)
     - لینک‌های دانلود `<a ... download ... href="...">` یا `<a href="https://...(.mkv|.mp4|.avi|.mov|.webm|.zip|.rar)">` (با فیلتر کردن تریلر و `.apk`!).
     - کلیدهای JSON مثل `"download_url":"https://..."` یا `"direct_url":"https://..."` (با unescape کردن `\/`).

2. **در `CardinalDownloadManager.kt` (`download(...)`, خط `291`):**
   - یک پارامتر اختیاری جدید اضافه کنید:
     ```kotlin
     suspend fun download(
       url: String,
       suggestedFileName: String? = null,
       mimeType: String? = null,
       category: DownloadCategory = DownloadCategory.FILE,
       chatTitle: String? = null,
       referer: String? = null,
     ): DownloadState
     ```
   - `var currentReferer: String? = referer?.trim()?.takeIf { it.startsWith("http", true) }` مقداردهی شود (به جای `null`!).
   - وقتی پاسخ `Content-Type` برابر `text/html` بود یا بدنه با HTML شروع شد (`looksLikeHtml`):
     - اول `tryFollowHtmlWrapper` تلاش کند لینک مستقیم ویدیو یا ریدایرکت جدید را استخراج کند (تا `htmlHops < 3`).
     - اگر استخراج نشد و تا الان با `Referer` دامنه مبدا یا بدون `Range` تلاش نکرده بود، یک بار دیگر با `Referer = originForUrl(currentUrl)` (یا اگر قبلاً با Referer رفته بود یک بار بدون Referer) و با `disableRangeForThisDownload = true` مجدداً تلاش کند!
   - هنگام ریدایرکت از `http` یا `https` به دامنه دانلود دیگر، از `CookieJar` سبک در همان کلاینت دانلود (یک `InMemoryCookieJar` اختصاصی برای هر درخواست `downloadClient`) استفاده کنید تا سرورهایی که در ریدایرکت اول کوکی سشن ست می‌کنند و در هاپ دوم فایل را می‌دهند (مثل برخی سرورهای HexDL) بدون خطا فایل را تحویل دهند!
   - اگر `total > 0L` بود و دانلود ناموفق به علت HTML بودن صفحه مقصد بود، پیام خطای واضحی بدهید که کاربر متوجه شود لینک از سمت سرور به صفحه وب هدایت شده است (و از منوی لینک بتواند در مرورگر باز کند).

---

### فایل ۶: `app/src/main/java/com/example/ui/screens/AnimeDetailOverlay.kt` و `app/src/main/java/com/example/ui/viewmodel/AnimeHubViewModel.kt`

1. **در `AnimeDetailOverlay.kt`:**
   - **پاس دادن `referer` هنگام شروع دانلود (خط `984`):**
     ```kotlin
     val res = downloadManager.download(
       url = dl.url,
       suggestedFileName = fileName,
       category = DownloadCategory.VIDEO,
       chatTitle = heroTitle,
       referer = (detail?.url?.ifBlank { siteBaseUrl } ?: siteBaseUrl).takeIf { it.startsWith("http", true) },
     )
     ```
   - **پخش آنلاین HexDL در پلیر داخلی (خط `200` و `216`):**
     - در `firstPlayableStream` (خط `200`) و `quickPlayStream` (خط `1100`): برای `hexdl` اگر در همان قسمت لینک دانلود مستقیم قابل پخش (`!it.isDir && it.isPlayableVideo()`) وجود دارد، آن را به عنوان اولویت اول پخش داخلی در نظر بگیرید؛ و در `launchStream(stream)` (خط `216`):
       - **به جای فرستادن مستقیم `hexdl_external` به Chrome Custom Tab (که خطا می‌داد!)**, آن را به **`onPlayNative(stream)`** بفرستید تا `AnimeHubViewModel.openNativePlayer(stream)` از طریق `resolveHexdlPlayback` (و fallback لینک مستقیم همان قسمت) در **ExoPlayer داخلی با `Referer: https://hexdl.com/`** پخشش کند!
   - **اطمینان از نمایش خوانای حجم (`dl.size`) در ردیف دانلود (خط `1468`):**
     - اگر `dl.size.isNotBlank()` باشد، آن را به‌صورت بج خوانا و واضح در کنار `metaText` (یا به رنگ قابل‌تشخیص کنار کیفیت) نمایش دهید.

2. **در `AnimeHubViewModel.kt`:**
   - **در `extractAnimexDir` (خط `770`) و `extractAllAnimexDirsAndCallback` (خط `810`):**
     - هر دو بلاک ساخت `extraStreams` برای Animex را **حذف کنید** (`streams = emptyList()` برای Animex)، پوشه بازشده را با مقایسه `AnimeSiteHelpers.canonicalAnimexKey` از `downloads` حذف کنید، و `mergedDl` را با `distinctBy { AnimeSiteHelpers.canonicalAnimexKey(it.url) }` یکتا کنید!
   - **در `openNativePlayer(stream)` (خط `935`):**
     - یک شاخه برای `stream.playerType == "hexdl_external" || stream.url.contains("hexdl.com/player/", ignoreCase = true)` اضافه کنید:
       1. `isResolvingStream = true`
       2. فراخوانی `OnDeviceAnimeEngine.resolveHexdlPlayback(stream.url, detailUrl)`
       3. اگر `resolved?.streamUrl?.isNotBlank() == true`: باز کردن در `activePlayerStream` با `url = resolved.streamUrl`, `subtitleUrl = resolved.subtitleUrl`, `activePlayerWatchUrl = detailUrl.ifBlank { "https://hexdl.com/" }` (تا `Referer` دقیق به ExoPlayer برسد!).
       4. اگر `resolved?.isGeoBlocked == true`: اول چک کند آیا دانلود مستقیم ویدیویی برای همان `(season, episode)` موجود است؛ اگر نبود پیام دقیق `"برای پخش آنلاین از HexDL لطفاً فیلترشکن خود را خاموش کنید."` نمایش دهد.
       5. اگر `resolved == null`: اول به لینک دانلود مستقیم همان `(season, episode)` در `detail?.downloads` fallback بزند (با `Referer = detailUrl`) و اگر آن هم نبود، در نهایت `openWebViewPlayer(stream)` یا پیام خطای شفاف نمایش دهد.
   - **افزودن `suspend fun enrichShareCard(card: SharedAnimeCard): SharedAnimeCard`:**
     ```kotlin
     suspend fun enrichShareCard(card: SharedAnimeCard): SharedAnimeCard {
       val hasDesc = card.description.trim().length >= 20
       val hasGenres = card.genres.isNotEmpty()
       if (hasDesc && hasGenres) return card
       val sites = _uiState.value.sites
       val siteObj = resolveSiteForCard(
         sites = sites,
         siteKey = card.siteKey,
         url = card.url,
         siteName = card.siteName,
       )
       val detail = kotlinx.coroutines.withTimeoutOrNull(5500L) {
         OnDeviceAnimeEngine.fetchDetail(siteObj, card.url, forceRefresh = false)
       } ?: return card
       return card.copy(
         title = card.title.ifBlank { detail.title },
         poster = card.poster.ifBlank { detail.poster },
         year = card.year.ifBlank { detail.year },
         rating = AnimeSiteHelpers.cleanValidRating(card.rating).ifBlank { AnimeSiteHelpers.cleanValidRating(detail.rating) },
         genres = if (hasGenres) card.genres else detail.genres.take(6),
         description = if (hasDesc) card.description else detail.description.trim().take(600),
       )
     }
     ```

---

### فایل ۷: `app/src/main/java/com/example/ui/screens/AnimeHomeScreen.kt` و `app/src/main/java/com/example/ui/components/AnimeShareComponents.kt`

این بخش تضمین می‌کند که **هر کارت انیمه اشتراک‌گذاری‌شده (چه از بنر/کارت صفحه اصلی و چه از صفحه جزئیات)** همیشه دارای **خلاصه داستان و ژانر کامل** باشد:

1. **در `AnimeHomeScreen.kt`:**
   - در `onShareItem` (خط `368`): همچنان `shareTarget = SharedAnimeCard(...)` را بسازید، اما به `AnimeSharePickerSheet(...)` پارامتر جدید `onEnrichCard = { c -> viewModel.enrichShareCard(c) }` را پاس دهید!
   - هنگام باز کردن `AnimeVideoPlayerDialog` (خط `492`): مطمئن شوید وقتی `stream` متعلق به `hexdl` است، `effectivePlayerReferer` برابر `"https://hexdl.com/"` (یا `detailUrl`) پاس داده می‌شود تا ExoPlayer با هدر `Referer` پخش کند.

2. **در `AnimeShareComponents.kt` (`AnimeSharePickerSheet`):**
   - پارامتر اختیاری جدید اضافه کنید:
     ```kotlin
     onEnrichCard: (suspend (SharedAnimeCard) -> SharedAnimeCard)? = null,
     ```
   - داخل `AnimeSharePickerSheet`:
     ```kotlin
     var resolvedCard by remember(card.url) { mutableStateOf(card) }
     var isEnriching by remember(card.url) {
       mutableStateOf(onEnrichCard != null && (card.description.trim().length < 20 || card.genres.isEmpty()))
     }
     val enrichDeferred = remember(card.url) {
       kotlinx.coroutines.CompletableDeferred<SharedAnimeCard>()
     }

     LaunchedEffect(card.url) {
       if (onEnrichCard != null && (card.description.trim().length < 20 || card.genres.isEmpty())) {
         isEnriching = true
         val enriched = runCatching { onEnrichCard(card) }.getOrDefault(card)
         resolvedCard = enriched
         isEnriching = false
         enrichDeferred.complete(enriched)
       } else {
         enrichDeferred.complete(card)
       }
     }
     ```
   - هنگام کلیک کاربر روی هر چت برای ارسال (خط `307–316`):
     ```kotlin
     sendingChatId = targetChat.id
     scope.launch {
       val finalCard = if (isEnriching) {
         runCatching { enrichDeferred.await() }.getOrDefault(resolvedCard)
       } else {
         resolvedCard
       }
       val payload = AnimeShareCodec.encode(finalCard)
       when (val res = repo.sendMessage(targetChat.id, SendMessageRequest(messageType = "text", body = payload))) {
         ...
       }
     }
     ```
   - همچنین در پیش‌نمایش بالای `AnimeSharePickerSheet` و در `AnimeShareBubble` و `LockedSharedAnimePreviewDialog`، بررسی کنید که اگر `genres` غیرخالی است (تا ۵ تگ) و `description` غیرخالی است، همیشه تمیز و بدون سانسور رندر شوند.

---

### فایل ۸: `app/src/main/java/com/example/ui/screens/HomeScreen.kt` (رفع پرش لیست چت‌ها به پایین هنگام دریافت پیام جدید)

در خطوط `1161–1195` فایل `HomeScreen.kt` (دقیقاً بعد از تعریف `val chatListState = rememberLazyListState(...)` داخل `HorizontalPager`):

- **علت باگ:** چون `LazyColumn` از `key = { "${pageItem.stableId}_${it.id}" }` استفاده می‌کند، وقتی کاربر در بالای لیست (`index == 0`) ایستاده و پیام جدیدی چت B را از ردیف‌های پایین به ردیف `0` می‌آورد، Compose اسکرول را روی کلید آیتم قبلی (که حالا ردیف `1` شده) قفل می‌کند و چت جدید بالای صفحه خارج از دید کاربر می‌ماند!
- **راه‌حل دقیق و بدون پرش:**
  ```kotlin
  // Keep chat list anchored at the very top when user is already at top and a new message promotes another chat to index 0
  val topChatId = pageChats.firstOrNull()?.id
  val topChatOrderSig = remember(pageChats) {
    pageChats.take(3).joinToString(",") { "${it.id}:${it.lastMessage?.id ?: 0L}" }
  }
  var userPinnedToTop by remember(pageItem.stableId) { mutableStateOf(true) }
  var prevTopChatId by remember(pageItem.stableId) { mutableStateOf(topChatId) }

  // Update userPinnedToTop ONLY from actual scroll position when user scrolls or settles at top
  LaunchedEffect(chatListState) {
    snapshotFlow {
      Triple(
        chatListState.isScrollInProgress,
        chatListState.firstVisibleItemIndex,
        chatListState.firstVisibleItemScrollOffset,
      )
    }.collect { (scrolling, firstIdx, firstOffset) ->
      if (firstIdx == 0 && firstOffset <= 24) {
        userPinnedToTop = true
      } else if (scrolling) {
        userPinnedToTop = false
      }
    }
  }

  LaunchedEffect(topChatId, topChatOrderSig) {
    if (topChatId != null && prevTopChatId != null && topChatId != prevTopChatId) {
      if (userPinnedToTop && !chatListState.isScrollInProgress) {
        chatListState.scrollToItem(0, 0)
      }
    }
    prevTopChatId = topChatId
  }
  ```
  - **تضمین رفتار:**
    1. کاربر در بالای لیست است (`firstIdx == 0 && firstOffset <= 24`) -> `userPinnedToTop == true`.
    2. پیام جدید از چت دیگری می‌رسد -> `topChatId` تغییر می‌کند -> حتی اگر Compose در همان فریم `firstVisibleItemIndex` را به `1` ببرد، چون `isScrollInProgress == false` است، `userPinnedToTop` فالس نمی‌شود -> `chatListState.scrollToItem(0, 0)` فوراً اجرا می‌شود و چت جدید بلافاصله در بالای صفحه دیده می‌شود!
    3. کاربر دستی به پایین اسکرول کرده (`scrolling == true` و `firstIdx > 0`) -> `userPinnedToTop = false` -> پیام جدید هیچ پرشی ایجاد نمی‌کند و مزاحم خواندن لیست کاربر نمی‌شود!
    4. کاربر دوباره به بالای لیست برگردد -> `firstIdx == 0 && firstOffset <= 24` -> `userPinnedToTop` دوباره `true` می‌شود!
  - مطمئن شوید `androidx.compose.runtime.snapshotFlow` ایمپورت شده باشد.

---

## چک‌لیست تست و بیلد نهایی (الزامی قبل از تحویل APK)

1. **تست‌های واحد (`testDebugUnitTest`):**
   - تست `parseAnimexDetail` روی HTML دارای جفت لینک `animexstream.top/api/redirect?url=...` (با `%252F` و `%2B`) + لینک مستقیم `?dir=` (با `%2F` و `+`) برای کیفیت‌های `1080 x265`, `720 x265`, `480`:
     - تعداد `downloads` دقیقاً `3` (بدون تکرار!)،
     - کیفیت‌ها دقیقاً `["1080p x265", "720p x265", "480p"]` (بدون قاطی شدن `x265` در `480p`!)،
     - `streams.isEmpty() == true`!
   - تست `parseList` روی `AnimeNub` حاوی لینک `https://animenub.ir/manga/revenge-of-the-iron-blooded-sword-hound-manhwa` و یک سریال عادی: لینک `/manga/` مطلقاً حذف شود.
   - تست `parseAnimsterDetail` روی JSON یک سریال که `online_link_1080: null`, `online_link_film: null`, `link: null` دارد: هیچ ردیف `episode == 0` تولید نشود.
   - تست `parseHexdlDetail` روی HTML دارای `.hc-genres` (`/genre-series/...`), `.hc-desc-box`, لینک `/player/` دارای `&#038;`, و متن حجم فارسی (`۲۵۰ مگابایت` و `۱٫۲ گیگابایت`): `genres` غیرخالی، `description` غیرخالی، `size` دقیق، و هیچ `&#038;` در URLها نماند.
   - تست `parseAnimeNinjaDetail` روی HTML دارای `<div class="arc-genre-list"><button class="arc-genre">اکشن</button></div>`: `genres` شامل `"اکشن"` باشد.
   - تست `parseAnimenubDetail` روی HTML دارای `.post_story` و `.post_genre` (و منوی بالای صفحه با ۳۰ ژانر دیگر): `description` از `.post_story` و `genres` فقط از `.post_genre` باشد.
2. **اجرای کامل بیلد و تست:**
   ```bash
   ./gradlew testDebugUnitTest assembleDebug
   ```
   و در صورت نیاز `assembleRelease` — بدون هیچ خطای کامپایل یا شکست تست!
