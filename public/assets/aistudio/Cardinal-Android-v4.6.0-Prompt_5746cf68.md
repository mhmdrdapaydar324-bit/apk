# پرامپت آپدیت کاردینال اندروید نسخه `4.6.0` (`versionCode = 460`)
### رفع قطعی لود نشدن تصاویر `Anime-Ninja` + ارتقای موتور انیمه (`Animster` سینمایی، استریم بومی `HLS + VTT` برای `Anime-Ninja`، `AnimeNub`، `Animex`، `HexDL`)

> **مخزن هدف:** `https://github.com/mhmdrdapaydar324-bit/apk` (پایه: کامیت `be93433` — نسخه `4.5.0` / `versionCode = 450`)
> **اصل کلیدی حفظ‌شده:** استخراج ۱۰۰٪ روی دستگاه کاربر (`OnDeviceAnimeEngine`) و بدون فشار روی هاست. هیچ قابلیت قبلی (چت، تماس، وضعیت، ایتم‌های UI، پریمیم آبی/زرد/قرمز، دانلودمنیجر، ExoPlayer، WebView) نباید حذف یا شکسته شود.

---

## ۱. ارتقای نسخه (`app/build.gradle.kts`)
در فایل `app/build.gradle.kts`:
- `versionCode = 460`
- `versionName = "4.6.0"`

---

## ۲. رفع قطعی مشکل لود نشدن تصاویر `Anime-Ninja` در اندروید (ریشه‌یابی دقیق روی کد `be93433`)

### علت ریشه‌ای کشف‌شده در کد فعلی (`v4.5.0`):
1. در `app/src/main/java/com/example/data/anime/AnimeSiteHelpers.kt` (تابع `decodeAnimeNinjaPoster` خط ۲۱۳)، آدرس‌های `https://www.anime-ninja.com/media/p/<base64>.webp` و `.../media/t/<base64>.jpg` مستقیم به آدرس‌های خام `https://s4.anilist.co/...` (برای پوستر انیمه‌ها) و `https://vod.ninjaotaku.com/stream/.../poster.jpg` (برای تامبنیل قسمت‌ها) دیکد می‌شوند.
2. روی اکثر اینترنت‌های ایران (بدون فیلترشکن)، `s4.anilist.co` و `vod.ninjaotaku.com` دچار اختلال/تایم‌اوت/فیلتر هستند و خود `www.anime-ninja.com/media/...` هم پشت WAF گاهی خطا یا کندی شدید می‌دهد.
3. در `AnimeHomeScreen.kt` (خطوط ۹۶۷، ۱۰۹۶، ۱۴۱۰) و `AnimeDetailOverlay.kt` (خطوط ۲۱۸، ۶۶۲)، کامپوننت `AsyncImage` فقط یک URL تکی به `ImageRequest` می‌دهد و **هیچ مکانیزم Fallback چندمرحله‌ای روی خطا (`onError`) ندارد**.

### راه‌حل قطعی و تست‌شده با `HTTP 200 image/jpeg` (WordPress Photon CDN + Fallback خودکار ۳ مرحله‌ای):

#### الف) تغییر در `app/src/main/java/com/example/data/anime/AnimeSiteHelpers.kt`:
1. یک تابع عمومی `wrapPhotonImageUrl` اضافه کنید:
```kotlin
private val PHOTON_CDN_HOSTS = setOf(
  "s4.anilist.co",
  "s3.anilist.co",
  "s2.anilist.co",
  "s1.anilist.co",
  "vod.ninjaotaku.com",
  "vod2.anime-ninja.org",
)

fun wrapPhotonImageUrl(rawUrl: String, width: Int = 480, shard: Int = 0): String {
  val clean = fixDoubleSlash(rawUrl.trim())
  if (clean.isBlank()) return ""
  if (clean.contains(".wp.com/", ignoreCase = true)) return clean
  val uri = runCatching { android.net.Uri.parse(clean) }.getOrNull() ?: return clean
  val host = uri.host?.lowercase() ?: return clean
  if (host !in PHOTON_CDN_HOSTS) return clean
  val stripped = clean.replace(Regex("^https?://", RegexOption.IGNORE_CASE), "")
  val sep = if (stripped.contains("?")) "&" else "?"
  val safeShard = shard.coerceIn(0, 3)
  return "https://i${safeShard}.wp.com/${stripped}${sep}w=${width}&ssl=1"
}
```

2. تابع `decodeAnimeNinjaPoster(rawUrl: String, width: Int = 480): String` را آپدیت کنید تا بعد از دیکد Base64 URL-safe، آدرس‌های `s4.anilist.co` و `vod.ninjaotaku.com` را **بلافاصله با `wrapPhotonImageUrl(decoded, width = width, shard = 0)`** برگرداند:
```kotlin
fun decodeAnimeNinjaPoster(rawUrl: String, width: Int = 480): String {
  val clean = fixDoubleSlash(rawUrl.trim())
  val m = NINJA_MEDIA_RE.find(clean)
  if (m != null) {
    val decoded = runCatching {
      String(Base64.decode(m.groupValues[1], Base64.URL_SAFE or Base64.NO_WRAP))
    }.getOrNull()
    if (!decoded.isNullOrBlank() && (decoded.startsWith("http://") || decoded.startsWith("https://"))) {
      return wrapPhotonImageUrl(decoded, width = width, shard = 0)
    }
  }
  return wrapPhotonImageUrl(clean, width = width, shard = 0)
}
```

3. یک تابع جدید `posterFallbackChain(url: String): List<String>` در `AnimeSiteHelpers.kt` اضافه کنید که برای هر URL تصویر، زنجیره فالبک بدون تکرار بسازد:
   - اگر با `https://i0.wp.com/` شروع شود:
     1. خود URL (`i0.wp.com`)
     2. شارد دوم `https://i1.wp.com/...`
     3. شارد سوم `https://i2.wp.com/...`
     4. آدرس اصلی بدون Photon (`https://<origin_host>/<path>` بدون `?w=...&ssl=1`)
   - اگر `s4.anilist.co` یا `vod.ninjaotaku.com` خام بود:
     1. `i0.wp.com`
     2. `i1.wp.com`
     3. آدرس خام اصلی
   - برای سایر دامنه‌ها: `[url]`.

4. در `refererForPoster(posterUrl: String, siteBaseUrl: String): String?` حتماً دامنه‌های `.wp.com` (از جمله `i0.wp.com`, `i1.wp.com`, `i2.wp.com`, `i3.wp.com`) را به لیست `noRefererHosts` اضافه کنید تا `null` برگرداند (ارسال Referer اضافه به Photon CDN ممنوع است!).

#### ب) ساخت یک Composable مشترک و تمیز برای تمام پوسترها و تامبنیل‌های بخش انیمه:
در `app/src/main/java/com/example/ui/components/AnimePosterImage.kt` (یا داخل `AnimeHomeScreen.kt`) یک Composable به نام **`AnimePosterImage`** بسازید که از **`posterFallbackChain(url)`** استفاده کند:
- یک `var attemptIdx by remember(url) { mutableIntStateOf(0) }` نگه دارد.
- `currentUrl = chain.getOrElse(attemptIdx) { "" }`
- `AsyncImage` با `ImageRequest.Builder(context)`:
  - `.data(currentUrl)`
  - `.apply { AnimeSiteHelpers.refererForPoster(currentUrl, siteBaseUrl)?.let { addHeader("Referer", it) } }`
  - `.size(widthPx, heightPx)`
  - `.crossfade(0)`
  - `.bitmapConfig(if (lowRam) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888)`
  - `.listener(onError = { _, _ -> if (attemptIdx + 1 < chain.size) attemptIdx++ })`
- در حالت خالی/لود نشده یک پس‌زمینه گرادیان شیک با آیکون فیلم نمایش دهد.
- این `AnimePosterImage` را جایگزین همه `AsyncImage`های خام در:
  1. `AnimeHomeScreen.kt` (بنر Hero، کارت تامبنیل Hero، کارت‌های افقی Showcase، کارت‌های Grid، لیست نشان‌شده‌ها)
  2. `AnimeDetailOverlay.kt` (پوستر Hero جزئیات، بنر پس‌زمینه جزئیات، تامبنیل هر قسمت)
  کنید!

---

## ۳. ارتقای `Anime-Ninja`: استخراج مستقیم `master.m3u8` + زیرنویس فارسی `.vtt` برای پخش بومی در ExoPlayer

در `app/src/main/java/com/example/data/anime/OnDeviceAnimeParsers.kt` و `OnDeviceAnimeEngine.kt`:
1. در صفحه جزئیات `Anime-Ninja` (`parseAnimeNinjaDetail`)، برای هر قسمت از `episodes`:
   - تامبنیل قسمت (`thumbnail`) را با `AnimeSiteHelpers.decodeAnimeNinjaPoster(rawThumb, width = 360)` رد کنید تا همه تامبنیل‌های اپیزودها هم از طریق Photon CDN با سرعت بالا و بدون خطا لود شوند!
   - هر `AnimeStreamLink` آدرس صفحه `/watch/{code}/{slug}/{ep}` را دارد.
2. یک متد `suspend fun resolveAnimeNinjaStream(watchUrl: String): ResolvedNinjaStream?` به `OnDeviceAnimeEngine.kt` اضافه کنید:
   - HTML صفحه `watchUrl` را می‌گیرد (با OkHttp).
   - الگوی `https://vod2\.anime-ninja\.org/[^\s"'<>]+?\.m3u8` (یا هر آدرس `.m3u8` معتبر در HTML/JSON صفحه) و همچنین آدرس زیرنویس فارسی `.vtt` (`https://[^\s"'<>]+?\.vtt`) را استخراج می‌کند.
3. در `AnimeHubViewModel.kt -> openNativePlayer` (یا هنگام کلیک روی دکمه پخش قسمت در `Anime-Ninja`):
   - اگر لینک صفحه `/watch/...` بود، اول `resolveAnimeNinjaStream` را اجرا کند:
     - اگر `master.m3u8` پیدا شد ← مستقیم در **`AnimeVideoPlayerDialog` (ExoPlayer بومی)** پخش کند و اگر `.vtt` پیدا شد به عنوان `MediaItem.SubtitleConfiguration` فارسی (با `MimeTypes.TEXT_VTT` و زبان `"fa"`) به ExoPlayer متصل کند!
     - اگر به هر دلیل پیدا نشد ← خودکار در **`CardinalMediaWebViewDialog`** باز شود (صفر شکست!).

---

## ۴. ارتقای `Animster` در اندروید (همگام‌سازی کامل با نسخه وب `v3.14.0`)

در `AnimeSiteHelpers.kt` و `OnDeviceAnimeParsers.kt`:
1. **تب «🎬 انیمه سینمایی» (`movie`) برای Animster**:
   - در `AnimeSiteHelpers.genresForSite("animster")`: بعد از `all` («🔥 همه انیمه‌ها»)، گزینه `AnimeGenreOption("movie", "انیمه سینمایی", "🎬")` اضافه شود.
   - در `AnimeSiteHelpers.buildListUrl` برای `animster`: وقتی `genreKey == "movie"` باشد، URL شود:
     `"$base/archive/type/anime-movie"` (و برای صفحه > 1: `"$base/archive/type/anime-movie?page=$page"`).
   - **مهم:** هرگز `/archive/type/movie` نزنید (۴۰۴ می‌دهد!)؛ مسیر واقعی `/archive/type/anime-movie` است.
2. **لینک واقعی جزئیات سینمایی (`post_url`) در `parseAnimsterList`**:
   - در `OnDeviceAnimeParsers.kt -> parseAnimsterList`، الان خط `val detailUrl = "$base/anime/$slug"` برای فیلم‌های سینمایی خراب است (۴۰۴ می‌شود)!
   - اصلاح: اول `post_url` را از آبجکت JSON بخوانید و با `AnimeSiteHelpers.resolveUrl(base, p.optString("post_url"))` بسازید؛ فقط اگر `post_url` خالی بود از `"$base/anime/$slug"` (یا برای سینمایی `"$base/anime-movie/$slug"`) استفاده کنید!
3. **اولویت‌بندی انیمه‌های پخش‌شده قبل از «🔜 اکران 2027» در `parseAnimsterList`**:
   - در `animster.com` صفحه ۱ با ۷ انیمه `Not Yet Aired` سال 2027 (بدون لینک دانلود) شروع می‌شود.
   - از `p.optJSONArray("post_meta")?.optJSONObject(0)?.optString("mal_status")` یا `year >= 2027` تشخیص دهید آیا هنوز پخش نشده (`isUpcoming`)؛ اگر `isUpcoming` بود badge شود `"🔜 اکران $year"` (یا `"🔜 به‌زودی"`).
   - در انتهای `parseAnimsterList` آیتم‌ها را stable-sort کنید تا انیمه‌های پخش‌شده و دارای لینک دانلود اول نمایش داده شوند و آیتم‌های `isUpcoming` بعد از آن‌ها!
4. **پشتیبانی کامل از ساختار واقعی `film_dl` در `parseAnimsterDetail`**:
   - ساختار واقعی JSON سینمایی‌ها در `animster.com` تودرتوست:
     `film_dl[]` -> آرایه `film-dl-link[]` -> هر آیتم دارای `dl-film-link` (یا `quality-dl-link`), `dl-film-name` (کیفیت), `dl-film-size` (حجم), `subtitle`, `farsi` (دوبله) و در خود `post` فیلدهای `online_link_1080`, `online_link_720`, `online_link_480`, `online_link_film`!
   - هر دو ساختار (تودرتوی `film-dl-link` و تخت قدیمی) را پارس کنید.
   - اگر `downloads.isEmpty() && streams.isEmpty()` و `mal_status` برابر `Not yet aired` بود، فیلد `notice` را مقداردهی کنید:
     `"این عنوان هنوز پخش نشده است (اکران $year) و به‌محض انتشار لینک‌های دانلود و پخش آن فعال می‌شوند."`

---

## ۵. سه فیکس جراحی کوتاه روی `AnimeNub`, `Animex`, `HexDL` در `OnDeviceAnimeParsers.kt`

1. **`AnimeNub`**:
   - در `AnimeSiteHelpers.kt` برای `animenub`: مسیر پیش‌فرض لیست `listPath` اگر `"/"` بود به `"/category/series"` نگاشت شود تا صفحه‌بندی `/category/series/page/2/` بدون ۴۰۴ کار کند و تب `movie` («🎬 سینمایی‌ها» -> `/category/movie`) هم در `genresForSite("animenub")` باشد.
   - در `parseAnimenubDetail`: چون بسیاری از پست‌های `animenub.ir` تگ `og:image` ندارند، اگر `og:image` خالی بود، از `doc.selectFirst("img.wp-post-image, .post-thumbnail img, article img")` بخوانید (با `data-lazy-src` / `data-src` / `src`).
2. **`Animex`**:
   - در `parseAnimexList`: لینک‌های `/anime/feed/` و `/feed/` را رد کنید و عنوان را فقط از `h2/h3/.title` یا `img[alt]` بخوانید (عنوان `"انیمکس"` یا `"خانه"` رد شود).
   - در `parseAnimexDirectory`: لینک‌های نسبیِ شروع‌شده با `?dir=` باید نسبت به `origin + "/"` (نه نسبت به فایل فعلی) resolve شوند.
3. **`HexDL`**:
   - در `parseHexdlDetail`: لینک‌های تریلر (`/Trailer/` یا `trailer.mp4`) را از لیست `downloads` فیلتر کنید تا قاطی قسمت‌های دانلود نشوند.
   - برچسب `variant=dub` را `"دوبله فارسی"` و `variant=sub` را `"زیرنویس فارسی"` تشخیص دهید.
   - توجه: پلیر `hexdl.com/player/...` دارای هدر `CSP: frame-ancestors 'none'` است؛ در اندروید دکمه پخش آنلاین HexDL را مستقیم در **`openInChromeCustomTab`** (یا `CardinalMediaWebViewDialog` به عنوان صفحه Top-Level نه iframe) باز کنید تا با کوکی و نشست اصلی سایت بدون خطا پخش شود!

---

## ۶. تست و تایید نهایی (الزامی)
1. یک Unit Test جدید در `app/src/test/java/com/example/data/anime/AnimeSiteHelpersV46Test.kt` اضافه کنید که موارد زیر را تست کند:
   - `decodeAnimeNinjaPoster("https://www.anime-ninja.com/media/p/aHR0cHM6Ly9zNC5hbmlsaXN0LmNvL2ZpbGUvYW5pbGlzdGNkbi9tZWRpYS9hbmltZS9jb3Zlci9sYXJnZS9ieDIxLUVMU1l4M3lNUGNLTS5qcGc.webp")` خروجی دقیق `https://i0.wp.com/s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx21-ELSYx3yMPcKM.jpg?w=480&ssl=1` تولید کند.
   - `posterFallbackChain(...)` دقیقاً ۴ مرحله (`i0.wp.com` → `i1.wp.com` → `i2.wp.com` → `s4.anilist.co` خام) برگرداند.
   - `refererForPoster("https://i0.wp.com/s4.anilist.co/...", "https://www.anime-ninja.com")` مقدار `null` برگرداند.
   - `buildListUrl` برای `animster` با ژانر `"movie"` آدرس `/archive/type/anime-movie` تولید کند.
2. دستورات زیر را اجرا کنید و مطمئن شوید بدون خطا پاس می‌شوند:
   - `./gradlew testDebugUnitTest`
   - `./gradlew assembleDebug`
3. فقط فایل‌های تغییریافته را با پیام کامیت تمیز `fix(anime): route Anime-Ninja images via Photon CDN with fallback and upgrade parsers (v4.6.0)` کامیت کنید.
