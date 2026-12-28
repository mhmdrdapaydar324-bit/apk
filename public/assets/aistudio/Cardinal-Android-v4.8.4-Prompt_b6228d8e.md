# پرامپت جامع مهندسی ارتقای اپلیکیشن اندروید کاردینال (Cardinal Messenger) — نسخه `v4.8.4` (`versionCode = 484`)

> **مبنای سورس فعلی:** مخزن `https://github.com/mhmdrdapaydar324-bit/apk` — کامیت `af1035d` (`versionName = "4.8.3"`, `versionCode = 483`)  
> **هماهنگ با نسخه سرور و وب:** Cardinal Messenger Web + PHP API `v3.22.0` (پشتیبانی کامل از `thumb`, `width`, `height` در `media` object و `media_thumb`, `media_width`, `media_height` در `POST /chats/{id}/messages`)

---

## 🎯 خلاصه مأموریت و ۵ هدف اصلی این نسخه (`v4.8.4`)

این ارتقا باید **۵ ایراد کلیدی و عوامل مشابه آن‌ها** را به صورت **ریشه‌ای، مهندسی و بدون شکستن هیچ قابلیت موجودی** در سورس اندروید برطرف کند:

1. **پیش‌نمایش تار تلگرامی (Telegram-Style Blurred Micro-Thumbnail)** برای **عکس، ویدیو و گیف** پیش از دانلود شدن (روی همه‌ی نسخه‌های اندروید از **API 24 تا API 37** با بلور واقعیِ سریع بدون مصرف حجم اضافی).
2. **رفع کامل باگ ابعاد و کادر نمایش عکس و گیف (و ویدیو):** حذف حاشیه‌های سیاه اضافی (letterbox)، حذف بزرگ‌تر بودن کادر نسبت به محتوا و حذف پرش سایز هنگام باز شدن گفتگو.
3. **رفع ۱۰۰٪ ریشه‌ای فلاش لحظه‌ای «دانلود نشده ← دانلود شده»** هنگام خروج از گفتگو و ورود مجدد به آن برای **عکس، گیف، ویدیو، ویس و فایل** (حذف پرش `DownloadPreferences()` اولیه، تضمین sync hydration در `CardinalDownloadManager`، حذف فلاش `imgLoading`/`crossfade` روی فایل‌های لوکال و کش RAM، و حذف فریم سیاه اولیه در `LoopingGifVideoBox`).
4. **تلپورت آنی (Instant Jump / `scrollToItem`) بدون لگ و هنگ** هنگام کلیک روی **نوار پیام پین‌شده (Pinned Message)**، **دکمه رفتن به آخر گفتگو (Scroll-to-Bottom FAB)**، **پرش به پیام ریپلای‌شده** و **پرش نتایج جستجو** (جایگزینی `animateScrollToItem` سنگین که باعث رندر کردن صدها آیتم میانی و هنگ UI می‌شود).
5. **ممیزی و رفع باگ‌های مشابه در سایر بخش‌های رسانه و اسکرول:** هماهنگ‌سازی `VoiceMessageCard`، کارت ویدیو (`isVideo`)، ارسال مجدد گیف‌های ذخیره‌شده، نرمال‌سازی کلید URL در `CardinalDownloadManager` و ارتقای `versionCode = 484` و `versionName = "4.8.4"`.

---

## ⚠️ قوانین و محدودیت‌های حیاتی پروژه (تغییر ندهید!)

- در `app/build.gradle.kts` به **`signingConfigs`، `applicationId` و `buildTypes`** دست نزنید؛ **فقط** `versionCode = 484` و `versionName = "4.8.4"` را به‌روزرسانی کنید.
- ساختار Room و سازگاری عقب‌رو با پیام‌های قدیمی (که `thumb`، `width` یا `height` ندارند — یعنی `null` هستند) باید **۱۰۰٪ حفظ شود** و هیچ کرشی روی پیام‌های قدیمی رخ ندهد.
- اصل **Zero Auto-Download** برای رسانه‌هایی که کاربر دانلود خودکارشان را خاموش کرده (و برای تمام گیف‌های دانلودنشده) باید به صورت سخت‌گیرانه حفظ شود: در حالت دانلودنشده **هرگز** `media.url` اصلی را از اینترنت دانلود نکنید؛ پیش‌نمایش تار **منحصراً** از رشته سبک `media.thumb` (`data:image/jpeg;base64,...` با حجم ~۰.۶ تا ۱.۵ کیلوبایت که همراه JSON پیام می‌آید) ساخته می‌شود.
- کارایی روی گوشی‌های کم‌رم (`CardinalApplication.effectiveLowRam` و `effectiveUltraLowEnd`) نباید افت کند؛ بلور کردن یک ریزتصویر `32×32` پیکسل زیر ۰.۳ میلی‌ثانیه طول می‌کشد و حافظه ناچیزی (~۴ کیلوبایت) مصرف می‌کند.

---

## 📦 بخش ۱: پیش‌نمایش تار تلگرامی (Telegram-Style Blurred Preview) برای عکس، ویدیو و گیف

### ۱-۱. به‌روزرسانی مدل‌های API (`app/src/main/java/com/example/data/model/ApiModels.kt`)

1. در **`MediaDto`** (حوالی خط `337`):
   فیلدهای اختیاری زیر را با مقدار پیش‌فرض `null` اضافه کنید (کاملاً سازگار با Moshi و Room JSON cache):
   ```kotlin
   @Json(name = "thumb") val thumb: String? = null,
   @Json(name = "width") val width: Int? = null,
   @Json(name = "height") val height: Int? = null,
   ```
   و یک property کمکی برای نسبت ابعاد معتبر اضافه کنید:
   ```kotlin
   val declaredAspectRatio: Float?
     get() {
       val w = width ?: return null
       val h = height ?: return null
       return if (w > 0 && h > 0) w.toFloat() / h.toFloat() else null
     }
   ```

2. در **`SendMessageRequest`** (حوالی خط `1068`):
   فیلدهای زیر را اضافه کنید تا هنگام ارسال پیام جدید از اندروید (به وب و اندروید دیگر) ریزتصویر و ابعاد واقعی روی سرور ذخیره شود:
   ```kotlin
   @Json(name = "media_thumb") val mediaThumb: String? = null,
   @Json(name = "media_width") val mediaWidth: Int? = null,
   @Json(name = "media_height") val mediaHeight: Int? = null,
   ```

### ۱-۲. تولیدکننده سریع ریزتصویر و ابعاد هنگام آپلود (`data/media/MediaThumbnailGenerator.kt` — فایل جدید)

یک object جدید و سبک در `com.example.data.media.MediaThumbnailGenerator` بسازید که پیش از/موازی با آپلود به Pomf (در `Dispatchers.IO`) برای **تصویر، ویدیو و گیف** خروجی زیر را تولید کند:

```kotlin
data class MediaPreviewMeta(
  val thumbDataUri: String? = null,
  val width: Int? = null,
  val height: Int? = null,
)
```

الزامات پیاده‌سازی `MediaThumbnailGenerator.extractFromUri(context: Context, uri: Uri, isVideo: Boolean): MediaPreviewMeta`:
- **برای تصاویر و گیف‌های تصویری (`!isVideo`)**:
  1. ابتدا با `BitmapFactory.Options().apply { inJustDecodeBounds = true }` ابعاد اصلی (`origW`, `origH`) را بخوانید و با `ExifInterface` (برای JPEG) جهت واقعی (Orientation 90°/270° → جابه‌جایی `origW`/`origH` و چرخش نهایی) را لحاظ کنید تا ابعاد و تصویر تار با نمایش واقعی دقیقاً یکی باشند!
  2. سپس با `inSampleSize` مناسب (هدف کوچک‌سازی به ضلع حدود `64–96px`) یک بیت‌مپ خیلی کوچک decode کنید، به حداکثر ضلع **`32px`** (با حفظ دقیق نسبت ابعاد `origW / origH`) `Bitmap.createScaledBitmap(..., filter = true)` بزنید.
  3. روی پس‌زمینه تیره `#121A26` (برای PNGهای شفاف) بکشید، با `Bitmap.CompressFormat.JPEG` و کیفیت **`52`** فشرده کنید، و اگر اندازه بایت `<= 6144` بود خروجی `"data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)` بسازید. همه‌ی `Bitmap`های میانی را `recycle()` کنید.
- **برای ویدیوها و گیف‌های ویدیویی (`isVideo`)**:
  1. از `MediaMetadataRetriever` با `setDataSource(context, uri)` داخل `try / finally { release() }` استفاده کنید.
  2. ابعاد واقعی را از `METADATA_KEY_VIDEO_WIDTH`، `METADATA_KEY_VIDEO_HEIGHT` و `METADATA_KEY_VIDEO_ROTATION` بخوانید (اگر rotation برابر `90` یا `270` بود عرض و ارتفاع را جابه‌جا کنید!).
  3. فریم اول را با `getFrameAtTime(200_000L, OPTION_CLOSEST_SYNC)` (یا fallback به `getFrameAtTime(0L)`) بگیرید، به حداکثر ضلع **`32px`** کوچک کنید و به JPEG کیفیت `52` و `data:image/jpeg;base64,...` تبدیل کنید.
  4. همه‌ی خطاها را داخل `runCatching` بگیرید تا هرگز جلوی ارسال پیام گرفته نشود.

### ۱-۳. اتصال به `ChatViewModel.kt` (حوالی خطوط `1855–1960`)

- در `launchMediaUploadJob(...)`:
  - برای فایل‌های غیر-ویس و غیر-`sendAsFile` (`!uploadState.isVoice && !uploadState.sendAsFile && uploadState.localUri != null`)، یک coroutine موازی `async(Dispatchers.IO)` برای فراخوانی `MediaThumbnailGenerator.extractFromUri(...)` اجرا کنید تا **هیچ تأخیر اضافی به زمان آپلود اضافه نشود**.
  - مقادیر `mediaThumb = previewMeta.thumbDataUri`، `mediaWidth = previewMeta.width`، `mediaHeight = previewMeta.height` را درون `SendMessageRequest(...)` (خط `1915`) قرار دهید.
  - همچنین به محض دریافت `uploadResult.url`، نسبت ابعاد و `thumbDataUri` را در `MediaAspectRatioCache` و `MediaBlurredThumbCache` ذخیره کنید تا حباب ارسالی خود فرستنده بلافاصله با ابعاد دقیق و بدون پرش نمایش داده شود.
- در `sendSavedGif(...)` (حوالی خط `1400`): اگر نسبت ابعاد یا `thumb` برای `gif.url` قبلاً در کش بود، آن را در `SendMessageRequest` قرار دهید.

### ۱-۴. موتور بلور سازگار با همه‌ی نسخه‌های اندروید (API 24 تا API 37) و کامپوننت `BlurredMediaPreviewLayer`

⚠️ **نکته بسیار مهم:** در Jetpack Compose، `Modifier.blur(...)` **فقط روی Android 12 (API 31+) کار می‌کند** و روی Android 7 تا 11 (API 24–30) عملاً هیچ تاری اعمال نمی‌کند!
- **راه‌حل قطعی، بسیار سریع و ۱۰۰٪ سازگار با همه‌ی گوشی‌ها (`minSdk = 24`):**
  1. یک LRU Cache سبک در حافظه (`LruCache<String, ImageBitmap>(120)`) به نام **`BlurredThumbBitmapCache`** بسازید (کلید: hash رشته `thumb` یا `url`).
  2. هنگام decode کردن رشته `data:image/...;base64,...` (که فقط `32×32` پیکسل است!):
     - ابتدا به اندازه متوسط `64×64` (با حفظ نسبت ابعاد و `filter = true`) upscale کنید، سپس یک تابع سبک و بدون وابستگی **`applyFastStackBlur(bitmap: Bitmap, radius: Int = 5)`** (یا ۲ پاس BoxBlur افقی+عمودی ساده روی آرایه `IntArray` پیکسل‌های `64×64` — زیر **۰.۲۵ میلی‌ثانیه**!) روی آن اجرا کنید.
     - روی Android 12+ هم می‌توانید علاوه بر آن یک نرم‌کنندگی ظریف داشته باشید یا همین بیت‌مپ بلورشده `64×64` را با `FilterQuality.Medium` و `ContentScale.Crop` رسم کنید — نتیجه دقیقاً **مانند پیش‌نمایش تار تلگرام**، نرم، بدون پیکسلی‌شدن، بدون نیاز به RenderScript منسوخ و با عملکرد یکسان روی Android 7 تا Android 16 خواهد بود!
  3. یک `@Composable` مشترک به نام **`BlurredMediaBackdrop(thumbDataUri: String?, fallbackBrush: Brush, modifier: Modifier = Modifier)`** بسازید که:
     - اگر `thumbDataUri` معتبر بود: بیت‌مپ بلورشده را از `BlurredThumbBitmapCache` (ابتدا **sync** اگر در کش RAM بود، تا صفر فلاش باشد؛ در غیر این صورت decode بسیار سریع و کش کردن) با `Image(..., contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())` رسم کند + یک لایه scrim تیره ظریف (`Color.Black.copy(alpha = 0.28f)`) رویش بکشد تا آیکون دانلود/پخش و درصد پیشرفت کاملاً خوانا باشند.
     - اگر پیام قدیمی بود و `thumbDataUri == null`: همان `fallbackBrush` گرادیان تیره شیک فعلی را نشان دهد (و برای ویدیویی که از قبل روی دیسک دانلود شده `localFile != null`، از فریم اول لوکال استفاده شود).
  4. **`BlurredMediaBackdrop` را در هر ۳ کارت رسانه در `CardinalComponents.kt` به کار ببرید:**
     - **تصویر دانلودنشده (`isImage` → `else`، حوالی خط `2500`)**: جایگزین گرادیان خالی شود!
     - **گیف دانلودنشده (`isGif` STATE 1، حوالی خط `2012`)** و **گیف مکث‌شده (`isGif` STATE 2، حوالی خط `2094`)**: جایگزین کادر تیره خالی شود!
     - **ویدیو دانلودنشده (`isVideo` وقتی `skipRemoteVideoThumb == true` یا قبل از آماده شدن فریم، حوالی خط `2605`)**: جایگزین گرادیان تیره خالی شود!

---

## 📐 بخش ۲: رفع ریشه‌ای اشتباه بودن ابعاد نمایش عکس، گیف و ویدیو (حذف کادر بزرگ‌تر و حاشیه اضافی)

### ریشه باگ در `af1035d`:
1. در `CardinalComponents.kt` خطوط `2335–2377` (`isImage`):
   - `naturalRatio` فقط در state محلی `remember(safeMediaUrl)` بود و هر بار با ورود به گفتگو `0f` می‌شد → ابتدا با سایز اشتباه `236.dp × 180.dp` رندر می‌شد و بعد می‌پرید.
   - برای نمایش عکس از `ContentScale.Fit` روی `Box(width = boxWidth, height = boxHeight)` با `minBubbleW = 136.dp`، `maxBubbleW = 264.dp` و `clampedRatio = resolvedRatio.coerceIn(0.42f, 2.6f)` استفاده شده بود؛ این ترکیب باعث می‌شد روی عکس‌های کوچک، خیلی باریک یا خیلی عریض، و یا به خاطر `Precision.INEXACT` در Coil، کادر بیرونی `Box` بزرگ‌تر از عکس واقعی باشد و حاشیه سیاه/خالی (letterbox) دور عکس بیفتد!
2. در `CardinalComponents.kt` خطوط `2008–2230` (`isGif`) و `3225–3278` (`LoopingGifVideoBox`):
   - روی `Box` بیرونی گیف نوشته شده بود: `.widthIn(min = 200.dp, max = 276.dp).heightIn(min = 120.dp, max = 380.dp).fillMaxWidth()`! این `.fillMaxWidth()` کادر گیف را بی‌دلیل تا کل عرض حباب (`276.dp`) کش می‌داد حتی وقتی گیف مربعی یا عمودی بود!
   - در STATE 1 ارتفاع ثابت `172.dp`، در STATE 2 ارتفاع ثابت `190.dp` + `ContentScale.Fit`، و در STATE 3 برای `image/gif` از `ContentScale.Fit` بدون نسبت ابعاد دقیق استفاده شده بود که اطراف گیف نوار سرمه‌ای/مشکی خالی می‌انداخت.
   - در `LoopingGifVideoBox` (`L3225`): `videoAspect` اولیه همیشه هاردکد `4f / 3f` بود و پس از آماده شدن `MediaPlayer` تازه تغییر می‌کرد و خود `TextureView` بدون ماتریس scaling گاهی باعث کشیدگی یا حاشیه می‌شد!
3. در `CardinalComponents.kt` خطوط `2633–2640` (`isVideo`):
   - کادر ویدیو همیشه `.fillMaxWidth().height(206.dp)` هاردکد داشت، پس برای ویدیوهای عمودی (9:16) کادر بیش از حد عریض و کوتاه بود و برای ویدیوهای افقی برش بدی داشت.

### راه‌حل قطعی و یکپارچه:

1. **ایجاد کش حافظه‌ای سریع `MediaAspectRatioCache`** (در `data/media/MediaAspectRatioCache.kt` یا بالای `CardinalComponents.kt`):
   - یک `ConcurrentHashMap<String, Float>` (با سقف ~۱۰۰۰ ورودی) که نسبت ابعاد (`width / height`) را بر اساس کلید نرمال‌سازی‌شده URL نگهداری می‌کند.
   - متد `resolveSyncRatio(url: String, media: MediaDto, localFile: File?, isVideo: Boolean): Float?`:
     1. اول `media.declaredAspectRatio` (از سرور `v3.22.0`) را چک کند (اگر معتبر بود در کش هم بگذارد و برگرداند).
     2. دوم از `MediaAspectRatioCache[url]` بخواند (در برگشت مجدد به گفتگو در **۰ میلی‌ثانیه** نسبت دقیق را برمی‌گرداند — صفر پرش ابعاد!).
     3. سوم اگر `localFile != null && !isVideo` بود: با `BitmapFactory.Options().apply { inJustDecodeBounds = true }` (فقط هدر فایل — زیر ۱ میلی‌ثانیه و بدون decode پیکسل!) + چک سریع `ExifInterface` برای JPEG، نسبت واقعی فایل لوکال را همان لحظه بخواند، در کش بگذارد و برگرداند!
     4. چهارم اگر از `AsyncImage` یا `MediaPlayer.onVideoSizeChanged` نسبت جدیدی به دست آمد، فوراً در `MediaAspectRatioCache[url]` ثبت شود.

2. **تابع ریاضی دقیق و مشترک محاسبه ابعاد حباب تلگرامی (`computeTelegramMediaBoxSize`)**:
   - یک تابع خالص (pure function) برای **هر سه نوع عکس، گیف و ویدیو** تعریف کنید (که در **همه‌ی حالات**: دانلودنشده، در حال دانلود، مکث‌شده و باز/در حال پخش، **دقیقاً یک اندازه واحد** برگرداند تا هیچ پرش چیدمانی بین حالت‌ها رخ ندهد!):
     ```kotlin
     data class MediaBoxSize(val width: Dp, val height: Dp)

     fun computeTelegramMediaBoxSize(
       aspectRatio: Float?,
       maxWidth: Dp = 256.dp,
       maxHeight: Dp = 320.dp,
       minWidth: Dp = 128.dp,
       minHeight: Dp = 104.dp,
       defaultRatio: Float = 4f / 3f,
     ): MediaBoxSize {
       val rawRatio = (aspectRatio?.takeIf { it.isFinite() && it > 0.05f } ?: defaultRatio)
       val clampedRatio = rawRatio.coerceIn(0.45f, 2.35f)
       // Fit strictly inside [maxWidth x maxHeight] while preserving clampedRatio with ZERO extra letterboxing
       var w = maxWidth
       var h = w / clampedRatio
       if (h > maxHeight) {
         h = maxHeight
         w = h * clampedRatio
       }
       if (w < minWidth) {
         w = minWidth
         h = (w / clampedRatio).coerceAtMost(maxHeight)
       }
       if (h < minHeight) {
         h = minHeight
         w = (h * clampedRatio).coerceAtMost(maxWidth)
       }
       return MediaBoxSize(width = w, height = h)
     }
     ```
   - **بسیار مهم برای عدم بزرگ‌تر بودن کادر از عکس/گیف واقعی:**
     - به جای `.fillMaxWidth()` روی کادر عکس و گیف، دقیقاً از **`.size(width = boxSize.width, height = boxSize.height)`** استفاده کنید (بدون `.fillMaxWidth()` اضافی و با کادر دقیقاً هماهنگ با `maxBubbleWidth` واقعی حباب پیام!).
     - اگر عکس ابعاد واقعی کوچک‌تر از `maxWidth` داشت (مثلاً یک استیکر یا تصویر `180×180px` با `media.width` و `media.height` مشخص)، با در نظر گرفتن `density` می‌توان سقف عرض را معقول نگه داشت یا حداقل با `ContentScale.Crop` کل کادر بدون هیچ حاشیه سیاه اضافی پر شود!
     - **حذف کامل `ContentScale.Fit` و پس‌زمینه خالیِ letterbox در `isImage` و `isGif`:**
       - در `isImage` (خطوط `2373` و `2407`) و در `isGif` (خطوط `2113` و `2178`): از **`ContentScale.Crop`** (و در Coil از `coil.size.Scale.FILL` و `Precision.AUTOMATIC`) استفاده کنید! چون نسبت `boxSize.width / boxSize.height` دقیقاً برابر با نسبت واقعی تصویر/گیف (در بازه `0.45..2.35`) محاسبه شده، `ContentScale.Crop` برای ۹۸٪ عکس‌ها و گیف‌ها **هیچ برشی ایجاد نمی‌کند** و برای موارد بسیار باریک/عریض مثل تلگرام لبه‌های کادر را کامل و شکیل پر می‌کند (صفر نوار سیاه و صفر کادر بزرگ‌تر از عکس!).
     - **اصلاح `LoopingGifVideoBox` (`CardinalComponents.kt:3225–3340`)**:
       - پارامتر `initialAspectRatio: Float?` را از بیرون (`resolvedGifRatio`) دریافت کند (دیگر `4f / 3f` هاردکد نباشد!).
       - اندازه `Box` بیرونی همان `Modifier.size(boxSize.width, boxSize.height)` دقیق باشد (بدون `.fillMaxWidth()`).
       - روی `TextureView` در `onVideoSizeChanged` و `onSurfaceTextureSizeChanged` یک **ماتریس Center-Crop (`Matrix`)** اعمال کنید تا نسبت تصویر ویدیو داخل `TextureView` هرگز کشیده نشود و هیچ حاشیه مشکی اطراف آن نماند!

---

## ⚡ بخش ۳: رفع ۱۰۰٪ ریشه‌ای فلاش لحظه‌ای «دانلود نشده ← دانلود شده» هنگام بازگشت به گفتگو (عکس، گیف، ویدیو، ویس، فایل)

### ۵ علت ریشه‌ای کشف‌شده در `af1035d` که باید همگی هم‌زمان برطرف شوند:

1. **علت ۱ — `DownloadPreferences()` خام به عنوان `initialValue` در `ChatDetailScreen.kt:296` و `CardinalComponents.kt:1912` و `VoiceAndMediaComponents.kt:112`:**
   - هر بار کاربر از گفتگو خارج شده و دوباره وارد `ChatDetailScreen` می‌شود، `downloadPreferencesFlow.collectAsStateWithLifecycle(initialValue = DownloadPreferences())` در فریم اول مقدار پیش‌فرض را برمی‌گرداند و ۲۰–۵۰ میلی‌ثانیه بعد مقدار واقعی DataStore می‌رسد! این تغییر ناگهانی باعث می‌شود `canAutoDownloadImg`، `autoPlayGifs`، `userTappedToPlayGif` (که کلیدش `remember(safeMediaUrl, downloadPrefs.autoPlayGifs)` است!) و `VoiceMessageCard` در فریم اول وضعیت اشتباه داشته باشند و فلاش بزنند.
   - **راه‌حل:**
     - در **`SessionPreferences.kt`** و **`CardinalApplication.kt`**:
       - یک `StateFlow<DownloadPreferences>` سراسری در سطح `CardinalApplication` به نام **`downloadPrefsState`** بسازید.
       - آخرین `DownloadPreferences` ذخیره‌شده را در یک `SharedPreferences` خیلی سبک (`cardinal_dl_prefs_mirror`) آینه (mirror) کنید و در `CardinalApplication.onCreate()` به‌صورت **سریع و همگام (sync)** به عنوان مقدار اولیه `_downloadPrefsState` بخوانید، و هم‌زمان در `appScope` تغییرات `downloadPreferencesFlow` را به `_downloadPrefsState` و mirror سینک کنید!
       - در **`ChatDetailScreen.kt`**، **`CardinalComponents.kt`** و **`VoiceAndMediaComponents.kt`**: به جای `downloadPreferencesFlow.collectAsStateWithLifecycle(initialValue = DownloadPreferences())`، مستقیماً از **`app.downloadPrefsState.collectAsStateWithLifecycle()`** استفاده کنید (بدون نیاز به `initialValue` اشتباه — مقدار واقعی از فریم ۰ حاضر است!).

2. **علت ۲ — تأخیر Async در `CardinalApplication.kt:189` (`downloadManager.hydrateIfNeeded()`) و احتمال mismatch کلید URL در `CardinalDownloadManager.kt`:**
   - در `af1035d`، `downloadManager.hydrateIfNeeded()` داخل `appScope.launch` (آسنکرون) اجرا می‌شود؛ بنابراین در شروع سریع یا بازگشت پس از Process Death، `getDownloadedRecord(url)` در فریم‌های اول `null` برمی‌گرداند و چند ده میلی‌ثانیه بعد ناگهان پر می‌شود و حالت کارت‌ها از «دانلود نشده» به «دانلود شده» می‌پرد!
   - **راه‌حل در `CardinalDownloadManager.kt`:**
     - یک متد کمکی `normalizeLookupKey(url: String): String` تعریف کنید (مثلاً trim کردن فضاهای خالی و استفاده از `Formatters.resolveMediaUrl(url) ?: url`). در `hydrateIndexFromDisk()` و `upsertRecord(...)` هر دو کلید (URL خام و URL نرمال‌سازی‌شده) را در `recordsByUrl` ثبت کنید.
     - درون `getDownloadedRecord(url: String?)`: اگر `!hydrated` بود، به‌صورت ایمن و thread-safe همان لحظه `hydrateIfNeeded()` را اجرا کند (فایل `downloads_index.json` بسیار کوچک است و فقط یک بار در کل طول عمر پروسه خوانده می‌شود)، و همچنین چک `File(rec.localPath).exists()` را روی کش سبکِ مسیرهای تأییدشده انجام دهد تا یک فایلِ دانلودشده هرگز در فریم اول `null` نشود!
     - در `CardinalApplication.onCreate()` هم `downloadManager.hydrateIfNeeded()` را به صورت مستقیم قبل از باز شدن اولین صفحه اجرا کنید (یا بلافاصله در بالاترین اولویت) تا هنگام ورود به اولین گفتگو از قبل ۱۰۰٪ آماده باشد.

3. **علت ۳ — فلاش `imgLoading = true` و `crossfade(100)` در `CardinalComponents.kt:2324–2425` (عکس دانلودشده):**
   - وقتی از چت خارج می‌شوید و برمی‌گردید، `LinkMediaCard` دوباره compose می‌شود و `var imgLoading by remember(safeMediaUrl) { mutableStateOf(true) }` دوباره `true` می‌شود! به همین دلیل به مدت ۱ تا ۳ فریم روی عکسِ **از قبل دانلودشده** دایره لودینگ + `crossfade(100)` می‌افتد و کاربر دقیقاً حس می‌کند عکس یک لحظه به حالت «دانلودنشده/در حال لود» رفته و دوباره باز شده است!
   - **راه‌حل در `CardinalComponents.kt` (`isImage`)**:
     - کلید کش Coil را پایدار و ثابت نگه دارید: `val stableCacheKey = remember(safeMediaUrl, maxWpx, maxHpx) { "media_img_${safeMediaUrl}_${maxWpx}x${maxHpx}" }` (مهم: کلید بر اساس `safeMediaUrl` باشد نه `modelData`! چون قبلاً وقتی `modelData` از `safeMediaUrl` به `localFile` تغییر می‌کرد، کلید کش عوض می‌شد و Coil عکس را از نو decode می‌کرد و فلاش می‌زد!!).
     - در ابتدای composition، به‌صورت **sync** بررسی کنید آیا بیت‌مپ در MemoryCache هست یا نه:
       ```kotlin
       val isInMemoryCache = remember(stableCacheKey, context) {
         Coil.imageLoader(context).memoryCache?.get(MemoryCache.Key(stableCacheKey)) != null
       }
       var imgLoading by remember(safeMediaUrl) { mutableStateOf(!isInMemoryCache && localFile == null) }
       ```
     - **برای فایل‌های محلی (`localFile != null`) و فایل‌های موجود در MemoryCache (`isInMemoryCache == true`)**:
       - `crossfade(false)` بگذارید تا تصویر **آنی در همان فریم اول بدون هیچ fade/فلاش** ظاهر شود!
       - و `CircularProgressIndicator` را **فقط** وقتی `localFile == null && imgLoading` است نمایش دهید (برای فایل لوکال که زیر چند میلی‌ثانیه باز می‌شود، نمایش اسپینر فقط فلاش زشت ایجاد می‌کند؛ به جای آن لایه زیرین می‌تواند `BlurredMediaBackdrop(media.thumb)` باشد!).

4. **علت ۴ — فلاش و سیاه‌شدن اولیه گیف در `CardinalComponents.kt:1980–2235` و `LoopingGifVideoBox` (`L3225–3270`):**
   - در `af1035d`:
     - `var gifLoading by remember(safeMediaUrl, isVideoGif) { mutableStateOf(!isVideoGif) }` باعث می‌شد روی گیف دانلودشده دوباره اسپینر/پس‌زمینه خالی فلاش بزند.
     - در `LoopingGifVideoBox`: تا زمانی که `TextureView` آماده شود و `MediaPlayer` فایل لوکال را `prepare` کند (حدود ۳۰ تا ۱۲۰ میلی‌ثانیه)، `TextureView` کاملاً **شفاف/سیاه** است و کاربر فریم اول را خالی/دانلودنشده می‌بیند! علاوه بر این، `LaunchedEffect(isChatScrolling) { delay(180L); mountPlayer = true }` در ورود به چت تأخیر اضافی می‌انداخت.
   - **راه‌حل:**
     - در STATE 3 (پخش inline گیف دانلودشده) چه برای `isVideoGif` و چه برای `image/gif`:
       - **در لایه زیرینِ (زیر `LoopingGifVideoBox` / `AsyncImage`)** همیشه یک **فریم پس‌زمینه فوری** رندر کنید: اگر فریم اول گیف لوکال قبلاً کش شده یا `media.thumb` موجود است آن را زیر پلیر نشان دهید تا در آن چند ده میلی‌ثانیه آماده‌سازی `MediaPlayer`/`TextureView` **هرگز کادر خالی یا سیاه یا فلاش دانلودنشده دیده نشود**!
       - برای `LoopingGifVideoBox`: یک حالت `var firstFrameRendered by remember(sourceUrl) { mutableStateOf(false) }` (با شنیدن `MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START` یا `onSurfaceTextureUpdated`) نگه دارید تا تا لحظه رسم شدن اولین فریم واقعی ویدیو، لایه thumbnail/اولین فریم زیرین بدون هیچ پرشی نمایش داده شود.
       - زمانی که `isChatScrolling == false` (مثلاً لحظه ورود به گفتگو)، **`mountPlayer` از همان ابتدا `true` باشد بدون `delay(180L)`**؛ `delay(140L)` فقط وقتی اعمال شود که قبلاً `isChatScrolling == true` بوده و تازه اسکرول متوقف شده است!
       - برای `image/gif` لوکال: `crossfade(false)` بگذارید و `gifLoading` را وقتی فایل لوکال است و در کش حافظه هست `false` شروع کنید.

5. **علت ۵ — بررسی `downloadedRecordOverride` در `ChatDetailScreen.kt:2845` و `2946` و `MessageBubbleItem` (`L5273`):**
   - اکنون `ChatDetailScreen.kt` پارامتر `downloadedRecordOverride = null` و `useHoistedState = true` را به `MessageBubbleItem` ← `LinkMediaCard` پاس می‌دهد، ولی `LinkMediaCard` در خط `1904` خوشبختانه هنگام `null` بودن override به `downloadManager.observeRecord(safeMediaUrl)` با `initialValue = downloadManager.getDownloadedRecord(safeMediaUrl)` برمی‌گردد.
   - با اعمال اصلاحات بندهای ۱ و ۲ بالا (`app.downloadPrefsState` + `ensureHydratedSync` + کلید نرمال‌سازی‌شده در `recordsByUrl`), مقدار `initialValue` در فریم ۰ برای **همه‌ی کارت‌های عکس، گیف، ویدیو، ویس و فایل** ۱۰۰٪ دقیق و بدون کوچک‌ترین فلاش خواهد بود!
   - همچنین در `ChatDetailScreen.kt:2848` و `2949` مطمئن شوید `screenDownloadPrefs` از `app.downloadPrefsState.collectAsStateWithLifecycle()` خوانده می‌شود (نه از `downloadPreferencesFlow` با `initialValue = DownloadPreferences()`).

---

## 🚀 بخش ۴: تلپورت آنی (Instant Teleport / `scrollToItem`) روی پیام پین‌شده، دکمه رفتن به آخر چت و پرش‌های مشابه

### ریشه باگ در `af1035d`:
در **`ChatDetailScreen.kt`**، دقیقاً **۱۶ نقطه** از `listState.animateScrollToItem(...)` استفاده شده است که هنگام طولانی بودن تاریخچه گفتگو، Compose را مجبور می‌کند تک‌تک آیتم‌های بین مبدا و مقصد (ده‌ها/صدها حباب، عکس، گیف و ریچ‌تکست) را فریم‌به‌فریم measure و compose کند و باعث **لگ شدید، افت FPS و هنگ موقت UI** می‌شود!

### فهرست دقیق تمام نقاط نیازمند اصلاح در `app/src/main/java/com/example/ui/screens/ChatDetailScreen.kt`:

1. **نوار پیام پین‌شده (Pinned Message Bar — خط `1667`):**
   - **فعلی:** `listState.animateScrollToItem(idx)`
   - **الزامی:** جایگزینی با **تلپورت آنی `listState.scrollToItem(idx)`** (به همراه حفظ افکت highlight روی پیام مقصد و پشتیبانی کامل از حالتی که پیام پین‌شده هنوز در لیست فعلی لود نشده باشد و نیاز به `jumpToMessage` داشته باشد).

2. **دکمه رفتن به آخر گفتگو (Scroll-to-Bottom FAB — خط `3013`):**
   - **فعلی:** `listState.animateScrollToItem(0)`
   - **الزامی:** جایگزینی با **تلپورت آنی `listState.scrollToItem(0)`** (به همراه بستن فوری badge شمارنده خوانده‌نشده/رفتن به آخرین پیام بدون هیچ انیمیشن لگ‌دار).

3. **پرش روی پیام ریپلای‌شده / منشن / کوت (خطوط `537`, `2305`, `3002`):**
   - **فعلی:** `listState.animateScrollToItem(idx)` / `listState.animateScrollToItem(targetIndex)`
   - **الزامی:** جایگزینی با **تلپورت آنی `listState.scrollToItem(idx)`** (مثل تلگرام که روی کلیک ریپلای و پین با فاصله زیاد، آنی تلپورت می‌کند و فقط یک فلش highlight ملایم روی حباب مقصد می‌زند!).

4. **پرش بین نتایج جستجوی داخل گفتگو (خطوط `390`, `409`):**
   - **فعلی:** `listState.animateScrollToItem(idx)`
   - **الزامی:** جایگزینی با **تلپورت آنی `listState.scrollToItem(idx)`** تا جابه‌جایی سریع بین نتایج جستجو هیچ هنگی نداشته باشد.

5. **اسکرول بعد از ارسال پیام جدید (خطوط `509`, `794`, `805`, `2017`, `2024`, `2052`, `2068`, `3171`, `3185`):**
   - یک helper ساده درون `ChatDetailScreen.kt` تعریف کنید:
     ```kotlin
     suspend fun LazyListState.smartScrollToBottom() {
       if (firstVisibleItemIndex > 4) {
         scrollToItem(0)
       } else {
         scrollToItem(0) // یا در صورت فاصله <= 2 می‌توانید scrollToItem(0) برای پاسخگویی فوری بدون لگ استفاده کنید
       }
     }
     ```
     به صورت مشخص اگر کاربر بالای چت بوده (`firstVisibleItemIndex > 3`) و پیام فرستاد، **هرگز** `animateScrollToItem(0)` اجرا نشود و مستقیم `scrollToItem(0)` (تلپورت آنی) اجرا شود! همچنین برای جلوگیری از تداخل چند coroutine اسکرول هم‌زمان، قبل از `scrollToItem` در صورت نیاز از یک `scrollJumpJob?.cancel()` استفاده کنید.

---

## 🔍 بخش ۵: ممیزی و رفع باگ‌های مشابه در سایر بخش‌های اندروید

موارد زیر را نیز در همین نسخه `v4.8.4` همزمان بررسی و اصلاح کنید:

1. **کارت پیام صوتی (`VoiceAndMediaComponents.kt:65–125`):**
   - جایگزینی `app.repository.prefs.downloadPreferencesFlow.collectAsStateWithLifecycle(initialValue = DownloadPreferences())` با **`app.downloadPrefsState.collectAsStateWithLifecycle()`**.
   - استفاده از `downloadManager.getDownloadedRecord(safeUrl)`ِ تضمین‌شده (پس از `ensureHydratedSync`) تا ویس‌های دانلودشده هم هنگام ورود به گفتگو هیچ فلاش «دکمه دانلود ← دکمه پخش» نداشته باشند.

2. **کارت ویدیو (`CardinalComponents.kt:2595–2710`):**
   - حذف ارتفاع ثابت هاردکد `height(206.dp)` و استفاده از همان **`computeTelegramMediaBoxSize(resolvedVideoRatio)`** تا ویدیوهای عمودی (مثل ریلز/استوری ۹:۱۶) و افقی (۱۶:۹) با تناسب درست، بدون کادر بیش از حد عریض و بدون پرش نمایش داده شوند.
   - نمایش **`BlurredMediaBackdrop(media.thumb)`** روی ویدیوهای دانلودنشده (وقتی `skipRemoteVideoThumb == true` یا قبل از decode شدن فریم ویدیو).
   - ثبت خودکار نسبت ابعاد ویدیوهای دانلودشده در `MediaAspectRatioCache` هنگام خواندن metadata یا پخش در پلیر.

3. **کارت فایل دانلودشده (`isFileMode` در `CardinalComponents.kt`):**
   - با رفع `CardinalDownloadManager.ensureHydratedSync()` و نرمال‌سازی کلید URL در `recordsByUrl`، کارت فایل‌ها هم دیگر هنگام ورود به چت لحظه‌ای از «دانلودشده» به «دانلودنشده» فلاش نمی‌زند.

4. **آپدیت نسخه در `app/build.gradle.kts`:**
   - `versionCode = 484`
   - `versionName = "4.8.4"`

---

## ✅ چک‌لیست تست و معیارهای پذیرش نهایی (Acceptance Criteria)

پیش از پایان کار، موارد زیر را با build موفق (`./gradlew assembleDebug` یا `compileDebugKotlin`) و تست رفتاری تأیید کنید:

1. **پیش‌نمایش تار تلگرامی (عکس، ویدیو، گیف):**
   - با خاموش کردن دانلود خودکار، ارسال یک عکس، یک ویدیو و یک گیف (از وب `v3.22.0` یا اندروید `v4.8.4`): در سمت گیرنده قبل از دانلود شدن، **پیش‌نمایش تارِ واقعیِ خود محتوا** (با دایره دانلود/پخش و برچسب حجم) دیده می‌شود و **هیچ دانلودی از لینک اصلی** تا قبل از لمس کاربر انجام نمی‌شود.
   - روی اندروید زیر ۱۲ (API 24–30) و اندروید ۱۲+ (API 31–37) هر دو بلور نرم و واقعی نمایش داده می‌شود.
   - پیام‌های قدیمی (فاقد `thumb`/`width`/`height`) بدون کرش و با fallback زیبا رندر می‌شوند.
2. **ابعاد دقیق عکس، گیف و ویدیو:**
   - هیچ حاشیه سیاه اضافی (letterbox) دور عکس‌ها و گیف‌ها دیده نمی‌شود و کادر بیرونی بزرگ‌تر از خود عکس یا گیف نیست.
   - نسبت کادر در حالت دانلودنشده، مکث‌شده و بازشده یکسان است و هنگام دانلود شدن هیچ پرش ابعادی رخ نمی‌دهد.
3. **حذف کامل فلاش «دانلود نشده ← دانلود شده»:**
   - در گفتگویی که شامل عکس، گیف، ویدیو و ویسِ از قبل دانلودشده است، ۵ بار پشت سر هم از گفتگو خارج شوید و دوباره وارد شوید (هم با `autoDownload` روشن و هم خاموش، هم با `autoPlayGifs` روشن و هم خاموش): **هیچ رسانه‌ای** حتی به اندازه یک فریم به حالت «دانلود نشده» یا کادر سیاه یا اسپینر فلاش نمی‌زند.
4. **تلپورت آنی بدون لگ:**
   - در گفتگویی با بیش از ۵۰۰ پیام، کلیک روی **نوار پیام پین‌شده**، **دکمه رفتن به آخر چت**، **ریپلای به پیام‌های دور** و **نتایج جستجو** فوراً (زیر ۱ فریم) به مقصد تلپورت می‌کند بدون هیچ هنگ یا اسکرول انیمیشنی کند.
5. **بیلد تمیز:**
   - `versionCode = 484` و `versionName = "4.8.4"`؛ صفر خطای کامپایل Kotlin/KSP/Moshi و حفظ کامل `signingConfigs`.
