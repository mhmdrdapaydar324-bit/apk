# پرامپت ارتقای جراحی و رفع باگ اپلیکیشن اندروید کاردینال — نسخه `v4.7.1` (بر پایه کامیت `46b752d`)

> **مخزن هدف:** `https://github.com/mhmdrdapaydar324-bit/apk` (پایه: کامیت `46b752d` — نسخه `4.7.0` / `versionCode = 470`)
> **نسخه خروجی:** `versionCode = 471` و `versionName = "4.7.1"` در `app/build.gradle.kts`
> **نوع تغییر:** اصلاحات جراحی، دقیق و حداقلی روی ۴ فایل مشخص (بدون دستکاری سایر بخش‌های سالم `v4.7.0` مانند کارت اشتراک‌گذاری انیمه `CARDINAL_ANIME_CARD_V1`، کپی یک‌جای لینک کیفیت‌ها، قفل تیک قرمز و چت‌ها).

---

## ۱. رفع فوری باگ خالی شدن صفحه «خانه (انیمه)» و بزرگ‌شدن ۲ دکمه «مرور / علاقه‌مندی‌ها» (اولویت اول — حیاتی)

### ریشه دقیق باگ در کامیت `46b752d`
در فایل `app/src/main/java/com/example/ui/screens/AnimeHomeScreen.kt` (خطوط `681–708`, تابع `TabPill`):
- کامپوزابل `Surface` با `modifier = modifier.heightIn(min = 48.dp)` ساخته شده (بدون سقف ارتفاع `max`)، و درون آن `Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center)` قرار گرفته است!
- چون این `Row` داخل `Column(modifier = Modifier.fillMaxSize())` (خط `128`) قرار دارد، `Box(Modifier.fillMaxSize())` باعث می‌شود `TabPill` ارتفاع نامحدود (`100%` ارتفاع صفحه) بگیرد و تمام بخش‌های زیر آن (نوار جست‌وجو، چیپ سایت‌ها، فیلتر ژانر، Hero Spotlight و گرید کارت‌های انیمه) کاملاً به بیرون صفحه هل داده شوند!

### اصلاح قطعی در `AnimeHomeScreen.kt`
در تابع `TabPill` (خطوط `681–708`):
1. در `Surface(...)`: مقدار `modifier = modifier.heightIn(min = 48.dp)` را به ارتفاع ثابت **`modifier = modifier.height(44.dp)`** تغییر دهید.
2. در `Box(...)` داخل `Surface`: به‌جای `Modifier.fillMaxSize()` از **`Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 12.dp)`** با `contentAlignment = Alignment.Center` استفاده کنید تا تحت هیچ شرایطی ارتفاع عمودی صفحه را نبلعد.
3. در ردیف والد (`Row` حاوی دو `TabPill` در حوالی خطوط `130–160`): از `Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)` استفاده کنید و مطمئن شوید هیچ `.weight(1f)` عمودی روی این `Row` نباشد (فقط `.weight(1f)` افقی روی هر `TabPill`).
4. کل فایل `AnimeHomeScreen.kt` را بررسی کنید که هیچ `heightIn(min = ...)` دیگری با فرزند `fillMaxSize()` ترکیب نشده باشد.

---

## ۲. رفع باگ `🎬 F2MTV` (حذف کامل لینک تریلر + استخراج دقیق فصل‌ها و قسمت‌های سریال‌ها)

### ریشه دقیق باگ در کامیت `46b752d`
در فایل `app/src/main/java/com/example/data/anime/OnDeviceAnimeParsers.kt`:
1. در خط `790`، regex فیلتر `F2MTV_BAD_RE` فقط `/trailer` را رد می‌کند؛ بنابراین لینک‌های تریلر که `Trailer` در نام فایلشان است (مثل `...Official.Trailer.720p.mp4`) رد نمی‌شوند و به اشتباه به‌عنوان لینک دانلود/قسمت نمایش داده می‌شوند!
2. در `parseF2mtvDetail` (خطوط `846–960`)، ساختار اختصاصی سریال‌های Film2Media (`div.download-season` → `div.download-list` → `li` → `div.series-downloaditems` → `div.d-flex`) و فیلتر کردن دکمه‌های `a.require-login`، استخراج فالبک از `onclick="handleDownloadClick('...')"`, استخراج فالبک از `label.bulkcopy_series textarea`, و تفکیک فایل‌های صوت دوبله `.mka` از استریم ویدیو پیاده‌سازی نشده است.

### اصلاح قطعی در `OnDeviceAnimeParsers.kt`
1. **حذف ۱۰۰٪ تریلر و پیش‌نمایش:**
   - `F2MTV_BAD_RE` را به‌روزرسانی کنید تا هر URL حاوی `/profile/`, `[?&]playit=`, `trailer`, `teaser`, `preview`, `.apk`, `subzone.ir`, `t.me/`, `instagram.com`, `kmplayer.png` را رد کند.
   - یک helper به نام `isF2mTrailer(url: String, contextText: String): Boolean` بسازید که هم `url` را برای `trailer|teaser|preview` و هم `contextText` را برای `تریلر|تیزر|پیش‌نمایش|پیش نمایش` چک کند؛ همچنین هر عنصر داخل `[class*=trailer], [id*=trailer], .entry-trailer, .video-trailer, video` را نادیده بگیرید.
   - هر لینک `<a class="... require-login ...">` را به‌طور کامل رد کنید (ولی می‌توانید پارامتر `episode=N` در `href` همسایه `a.require-login` داخل همان `div.d-flex` را به عنوان شماره قسمت `N + 1` برای لینک مستقیم همان سطر بخوانید!).
2. **افزودن لایه ۱ اختصاصی سریال‌ها (`div.download-season`) در `parseF2mtvDetail`:**
   - روی تمام `doc.select("div.download-season, [class*=download-season]")` حلقه بزنید:
     - عنوان فصل را از `:scope > button, :scope > a[aria-controls], button[data-bs-toggle=collapse], .season-title, h2, h3` بخوانید و شماره فصل را با `AnimeSiteHelpers.extractSeason(seasonHeadText, fallback = sIdx + 1)` محاسبه کنید (حتماً مطمئن شوید `AnimeSiteHelpers.extractSeason` اعداد حروفی فارسی **`فصل اول` = 1 تا `فصل دهم` = 10** را پشتیبانی می‌کند!).
     - روی `.download-list`های داخل آن حلقه بزنید و عنوان نسخه (`دوبله فارسی` / `زیرنویس فارسی چسبیده`) را از `p.title, .title` یا کلاس `dub`/`dubbled`/`hardsub` بخوانید.
     - روی هر `li` حلقه بزنید: کیفیت را از `span` حاوی `کیفیت` (`nextElementSibling`)، انکودر را از `انکودر`، و حجم را از `حجم` بخوانید.
     - داخل `.series-downloaditems`:
       - برای هر `.d-flex`: ابتدا شماره قسمت فالبک را از `a.require-login[href]` (`[?&]episode=(\d+)` ← `+1`) بخوانید؛ سپس لینک مستقیم غیر `require-login` با پسوند ویدیویی (`.mkv|.mp4|.avi|.mov|.webm|.mka|.m3u8`) یا `F2MTV_CDN_RE` را استخراج کنید؛ اگر `href="#"` بود از `onclick` (`handleDownloadClick('https://...')`) استخراج کنید.
       - اگر از سطرهای `.d-flex` لینکی پیدا نشد، لینک‌های خط‌به‌خط داخل `label.bulkcopy_series textarea, textarea` را بخوانید.
3. **لایه ۲ فیلم‌های سینمایی (`.download-list` خارج از `.download-season`):**
   - همان منطق `.download-list` → `li` با رد کردن `a.require-login` و `isF2mTrailer(...)` و پشتیبانی از `onclick="handleDownloadClick('...')"`.
   - **تفکیک فایل صوتی `.mka`:** اگر فایل با `.mka|.mp3|.aac` تمام می‌شود یا کیفیتش `صوت دوبله` است، فقط به `downloads` اضافه شود و به `streams` (پخش آنلاین ویدیو) اضافه نشود. همچنین اگر `encoder` با `quality` یکسان است (مثلاً هر دو `1080p`) یا `Film2Media` است، در برچسب تکرار نشود.
4. **لایه ۳ و ۴ (فالبک امن + `notice` شفاف):**
   - فقط وقتی `downloads.isEmpty()` باشد، لینک‌های غیرتریلر خارج از تگ `<video>` و بلوک‌های تریلر اسکن شوند.
   - اگر پس از کل اسکن `downloads.isEmpty()` بود و صفحه حاوی `require-login` یا `ورود / ثبت‌نام` بود، **هرگز لینک تریلر برنگردانید** و در `notice` بنویسید:
     `"لینک‌های دانلود این عنوان در F2MTV ممکن است نیازمند ورود به حساب کاربری در سایت مبدا باشند — برای بررسی صفحه اصلی منبع را باز کنید."`

---

## ۳. همگام‌سازی `Anime-Ninja` با سرور جدید `vod.anime-ninja.com` و جلوگیری از نمایش صفحه سایت

### وضعیت واقعی سرور جدید `www.anime-ninja.com`
سایت انیمه‌نینجا سرور استریم خود را از `vod2.anime-ninja.org` به **`vod.anime-ninja.com`** منتقل کرده و روی استریم‌های جدیدش تگ `#EXT-X-KEY:METHOD=AES-128,URI="animeninja-key://0"` قرار داده که کلیدش فقط از `/api/vod-key` با نشست پلیر صفحه اصلی سایت صادر می‌شود.

### اصلاحات دقیق در اندروید
1. **`app/src/main/java/com/example/data/anime/AnimeSiteHelpers.kt` (خط `212`):**
   - `"vod.anime-ninja.com"` را در کنار `"vod2.anime-ninja.org"` به مجموعه `PHOTON_CDN_HOSTS` اضافه کنید.
2. **`app/src/main/java/com/example/data/anime/OnDeviceAnimeEngine.kt` (خطوط `227–286`):**
   - `NINJA_VOD_M3U8_RE` را به صورت زیر اصلاح کنید تا هر دو دامنه جدید و قدیم را پوشش دهد:
     ```kotlin
     private val NINJA_VOD_M3U8_RE = Regex(
       """https?://vod\d*\.anime-ninja\.(?:com|org)/[^\s"'<>\\]+?\.m3u8(?:\?[^\s"'<>\\]*)?""",
       RegexOption.IGNORE_CASE,
     )
     ```
   - فیلد `val keyProtected: Boolean = false` را به `ResolvedNinjaStream` اضافه کنید.
   - پس از پیدا کردن `m3u8`، با یک `fetchHtml` سریع (با `Referer = "https://www.anime-ninja.com/"`) محتوای `master.m3u8` و اولین variant (`v/f2/index.m3u8`) را بخوانید و اگر شامل `animeninja-key://` بود، `keyProtected = true` قرار دهید (بدون هیچ تلاش برای دور زدن کلید یا کنترل دسترسی سایت!).
3. **`app/src/main/java/com/example/ui/screens/AnimeDetailOverlay.kt` (و `AnimeVideoPlayerDialog.kt`):**
   - در `AnimeVideoPlayerDialog.kt`: برای دامنه `vod.anime-ninja.com` نیز `Referer = "https://www.anime-ninja.com/"` و `Origin = "https://www.anime-ninja.com"` را ست کنید.
   - وقتی کاربر روی پخش یک قسمت `anime_ninja_vod` کلیک می‌کند:
     - اگر `resolved.m3u8Url.isNotBlank() && !resolved.keyProtected` ← مستقیماً در **ExoPlayer بومی کاردینال (`AnimeVideoPlayerDialog`) با زیرنویس فارسی `.vtt`** پخش شود (بدون هیچ WebView/صفحه سایت!).
     - اگر `resolved.keyProtected == true` (یا استریم مستقیم بدون رمزنگاری یافت نشد) ← **صفحه کامل وب‌سایت انیمه‌نینجا را داخل WebView/پلیر برنامه باز نکنید**؛ به‌جای آن یک `AlertDialog` یا کارت تمیز کاردینال نمایش دهید که توضیح دهد سرور جدید انیمه‌نینجا این قسمت را با کلید رمزنگاری `AES-128` محدود به پلیر صفحه اصلی کرده است، با ۳ دکمه کاربردی:
       1. **«⚡ جست‌وجوی همین انیمه در سایت‌های پخش/دانلود مستقیم (Animster / AnimeNub / Animex)»** (بستن دیالوگ + جست‌وجوی خودکار عنوان/slug انگلیسی در صفحه اصلی انیمه!)
       2. **«▶ باز کردن مستقیم ویدیو در مرورگر (`#video`)»** (`Intent.ACTION_VIEW` روی `watchUrl + "#video"`)
       3. **«💬 دانلود زیرنویس فارسی (`.vtt`)»** (در صورت وجود `resolved.subtitleUrl`، شروع دانلود مستقیم زیرنویس فارسی).

---

## ۴. نسخه و چک‌لیست تست نهایی قبل از Commit

1. در `app/build.gradle.kts`:
   - `versionCode = 471`
   - `versionName = "4.7.1"`
2. پس از اعمال تغییرات، اجرای `./gradlew assembleDebug` (و/یا `compileDebugKotlin`) باید بدون هیچ خطا یا هشدار کامپایل عبور کند.
3. **چک‌لیست تست روی دستگاه:**
   - [ ] صفحه «خانه (انیمه)»: دو دکمه «✨ مرور» و «❤️ علاقه‌مندی‌ها» ارتفاع مرتب `44.dp` دارند و بلافاصله زیر آن‌ها نوار جست‌وجو، چیپ‌های ۷ سایت، فیلتر ژانر، Hero Spotlight و گرید کامل کارت‌های انیمه نمایش داده می‌شوند.
   - [ ] سایت **`🎬 F2MTV`**: روی یک سریال (دارای چند فصل/کیفیت) و یک فیلم باز شود → تمام قسمت‌ها با تفکیک فصل و کیفیت (و دکمه کپی یک‌جای کیفیت‌ها) نمایش داده شوند و **هیچ لینک تریلری** در لیست نباشد.
   - [ ] سایت **`Anime-Ninja`**: کلیک روی پخش آنلاین هرگز صفحه کل وب‌سایت را داخل برنامه/WebView نشان ندهد؛ اگر قسمت بدون رمزنگاری باشد مستقیم در ExoPlayer پخش شود، و اگر دارای `animeninja-key://` باشد کارت تمیز با دکمه ۱-کلیک جست‌وجو در سایت‌های جایگزین و دانلود زیرنویس فارسی نمایش داده شود.
   - [ ] کارت اشتراک‌گذاری انیمه (`CARDINAL_ANIME_CARD_V1`) برای کاربر عادی همچنان ۱۰۰٪ قفل (بدون لینک، بدون دکمه سایت، بدون بوکمارک) و برای کاربر تیک قرمز کاملاً باز باشد.
