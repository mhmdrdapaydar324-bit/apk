# پرامپت دقیق و مهندسی اصلاح پیش‌نمایش تار عکس در اپلیکیشن اندروید کاردینال — نسخه `v4.8.5` (`versionCode = 485`)

> **مبنای سورس فعلی:** مخزن `https://github.com/mhmdrdapaydar324-bit/apk` — کامیت `332a1f8` (`versionName = "4.8.4"`, `versionCode = 484`)  
> **هماهنگ با نسخه سرور و وب:** Cardinal Messenger Web + PHP API `v3.23.0` (دارای Endpoint جدید `GET /api/v1/media/thumb?msg_id={id}&format=json` و میکرو-تامبنیل `24px` با حجم ~۳۵۰ تا ۸۰۰ بایت)

---

## 🎯 مشکل فعلی در `332a1f8` (`v4.8.4`) و هدف دقیق این اصلاح (`v4.8.5`)

در نسخه `v4.8.4` (`332a1f8`) دو ایراد اصلی باعث شده بود پیش‌نمایش تارِ دانلودنشده برای عکس‌ها در عمل درست کار نکند:

1. **دانلود شدن کل عکس به‌صورت پیش‌فرض (`CardinalComponents.kt:1952–1955` + `SessionPreferences.kt:26,152,181`):**
   - مقدار پیش‌فرض `autoDownloadImagesWifi` برابر `true` بود، و در `LinkMediaCard` خط `1955` نوشته شده بود:
     ```kotlin
     val isRevealed = downloadedRecord != null || userTappedReveal || canAutoDownloadImg
     ```
   - در نتیجه روی Wi-Fi، `isRevealed` فوراً `true` می‌شد و `AsyncImage(model = safeMediaUrl)` **مستقیماً کل فایل اصلی عکس (چند مگابایتی!) را دانلود می‌کرد** — هم بدون اینکه کاربر حالت تارِ دانلودنشده را ببیند و هم بدون اینکه حتی فایل در `CardinalDownloadManager` ثبت شود!
2. **نبود پیش‌نمایش برای عکس‌های قدیمی و لینک‌های مستقیم (`media.thumb == null`):**
   - عکس‌هایی که قبل از `v4.8.4` ارسال شده بودند یا به‌صورت لینک مستقیم (`sendMediaLink`) ارسال می‌شدند، در دیتابیس `thumb == null` داشتند و در نتیجه در حالت دانلودنشده فقط یک کادر سرمه‌ای خالی (`fallbackBrush`) بدون پیش‌نمایش تار نمایش داده می‌شد.
3. **حجم و کیفیت بلور میکرو-تامبنیل:**
   - سایز میکرو-تامبنیل `32px` با کیفیت `52` کمی بزرگ‌تر از حد لازم بود و ۲ پاس BoxBlur روی `64px` گاهی کمی حالت پیکسلی (مربعی) باقی می‌گذاشت.

### ✅ رفتار نهایی مطلوب (دقیقاً مثل تلگرام):
- برای **تمام عکس‌های دانلودنشده** (چه جدید و چه قدیمی و چه لینک مستقیم): گوشی کاربر **هرگز کل عکس چند مگابایتی را دانلود نمی‌کند**؛ فقط یک **میکروتصویر بسیار سبک در حد ~۳۵۰ تا ۸۰۰ بایت (`24×24px`)** را در حالت **تار نرم و ابری** همراه با دایره دانلود و حجم فایل می‌بیند.
- **فقط وقتی کاربر خودش روی عکس تار ضربه زد**، عکس اصلی از طریق `CardinalDownloadManager` دانلود می‌شود (حین دانلود روی همان پیش‌نمایش تار، درصد پیشرفت می‌چرخد) و به محض اتمام دانلود، نسخه کامل و واضح نمایش داده و ذخیره می‌شود.
- برای خود فرستنده که عکس را آپلود کرده، چون فایل بلافاصله با `registerPreDownloadedFile` ثبت می‌شود، عکس خودش واضح است ولی گیرنده آن را در حالت تار دانلودنشده می‌بیند.

---

## ⚠️ قوانین غیرقابل تغییر پروژه
- در `app/build.gradle.kts` به `signingConfigs`، `applicationId` و `buildTypes` دست نزنید؛ فقط `versionCode = 485` و `versionName = "4.8.5"` را آپدیت کنید.
- به هیچ قابلیت دیگرِ پیاده‌شده در `332a1f8` (ابعاد دقیق `computeTelegramMediaBoxSize`، حذف فلاش ورود به چت، تلپورت آنی `scrollToItem` و `MediaAspectRatioCache`) آسیب نزنید.

---

## 🛠️ تغییرات دقیق خط‌به‌خط مورد نیاز

### گام ۱: تغییر پیش‌فرض دانلود خودکار عکس به `false` (با Migration تک‌باره) — `SessionPreferences.kt`

در `app/src/main/java/com/example/data/local/SessionPreferences.kt`:
1. در `data class DownloadPreferences` (خط `25`):
   ```kotlin
   data class DownloadPreferences(
     val autoDownloadImagesWifi: Boolean = false,
     val autoDownloadVoiceWifi: Boolean = true,
     val autoDownloadMobileData: Boolean = false,
     val autoDownloadMaxMb: Int = 5,
     val retentionDays: Int = 0,
     val autoPlayGifs: Boolean = true,
   )
   ```
2. یک کلید جدید DataStore و SharedPreferences برای دانلود خودکار تصاویر تعریف کنید (تا برای کاربران قبلی که هرگز آن را دستی عوض نکرده‌اند نیز حالت پیش‌فرض جدید «نمایش تار قبل از دانلود» فعال شود، اما اگر بعداً کاربر خودش در تنظیمات روشن کرد حفظ شود):
   - در `SessionPreferences`:
     - `private val autoDownloadImagesWifiKey = booleanPreferencesKey("auto_download_images_wifi_v2")` (به جای کلید قدیمی `v1` تا پیش‌فرض `false` برای همه کاربران اعمال شود!).
     - در `downloadPreferencesFlow` (خط `152`): `autoDownloadImagesWifi = prefs[autoDownloadImagesWifiKey] ?: false`
     - در `readDownloadPreferencesMirror()` (خط `181`): کلید SharedPreferences را `"auto_img_wifi_v2"` با مقدار پیش‌فرض **`false`** بگذارید و در `writeDownloadPreferencesMirror()` نیز در `"auto_img_wifi_v2"` ذخیره کنید!
     - در متدهای `setAutoDownloadImagesWifi(...)` و `clearSession()` هم از همان کلید جدید استفاده شود.

---

### گام ۲: افزودن Endpoint میکرو-تامبنیل ~۵۰۰ بایتی سرور (`GET /api/v1/media/thumb`)

برای اینکه **عکس‌های قدیمی و لینک‌های مستقیم (`media.thumb == null`)** هم بدون دانلود کل عکس چندمگابایتی، پیش‌نمایش تار چندصدبایتی بگیرند:

1. در **`app/src/main/java/com/example/data/model/ApiModels.kt`**:
   - در `MediaDto` (حوالی خط `337`): فیلد اختیاری زیر را اضافه کنید:
     ```kotlin
     @Json(name = "thumb_url") val thumbUrl: String? = null,
     ```
   - یک DTO سبک پاسخ میکرو-تامبنیل اضافه کنید:
     ```kotlin
     @JsonClass(generateAdapter = true)
     data class MediaThumbResponseDto(
       @Json(name = "msg_id") val msgId: Long = 0L,
       val thumb: String? = null,
       val width: Int? = null,
       val height: Int? = null,
     )
     ```

2. در **`app/src/main/java/com/example/data/remote/CardinalApiService.kt`**:
   ```kotlin
   @GET("media/thumb")
   suspend fun getMediaThumb(
     @Query("msg_id") msgId: Long,
     @Query("format") format: String = "json",
   ): Response<ApiEnvelope<MediaThumbResponseDto>>
   ```

3. در **`app/src/main/java/com/example/data/repository/CardinalRepository.kt`**:
   متد زیر را اضافه کنید:
   ```kotlin
   suspend fun fetchMediaMicroThumb(msgId: Long): ApiResult<MediaThumbResponseDto> =
     safeCall { api.getMediaThumb(msgId = msgId, format = "json") }
   ```

4. ایجاد یک فچر فوق‌سبک با کنترل همزمانی و کش دیسک (`app/src/main/java/com/example/data/media/RemoteMicroThumbFetcher.kt` — فایل جدید):
   - از یک `Semaphore(permits = 3)` برای حداکثر ۳ درخواست هم‌زمان استفاده کند.
   - یک `ConcurrentHashMap<Long, Boolean>` برای `inFlightOrAttempted` نگه دارد تا برای هر `msgId` در یک نشست حداکثر یک بار درخواست ارسال شود.
   - همچنین ریزتصویرهای دریافتی (~۵۰۰ بایت) را در یک پوشه سبک کش دیسک (`File(context.cacheDir, "micro_thumbs")`, فایل `${msgId}.txt`) ذخیره کند تا پس از بستن و باز کردن مجدد اپ، حتی همان ۵۰۰ بایت هم دیگر از سرور گرفته نشود!
   - وقتی نتیجه (`thumb`, `width`, `height`) آمد:
     1) در `BlurredThumbBitmapCache.putRawThumb(mediaUrl, thumb)` ثبت کند.
     2) اگر `width != null && height != null` بود در `MediaAspectRatioCache.putDimensions(mediaUrl, width, height)` ثبت کند.
     3) مقدار `thumb` را برگرداند تا کامپوزابل کارتِ عکس/گیف بلافاصله پیش‌نمایش تار را رندر کند!
   - **نکته حیاتی:** این فچر **فقط** زمانی صدا زده می‌شود که `downloadedRecord == null` و `media.thumb.isNullOrBlank()` و `BlurredThumbBitmapCache.getRawThumb(safeMediaUrl) == null` و `messageId != null && messageId > 0L` باشد. هرگز `media.url` اصلی را درخواست نمی‌کند!

---

### گام ۳: اصلاح قطعی رفتار `LinkMediaCard` برای عکس‌های دانلودنشده (`CardinalComponents.kt`)

در `app/src/main/java/com/example/ui/components/CardinalComponents.kt` (حوالی خطوط `1948–2675`):

1. **جداسازی کامل «دانلودشده واقعی» از «دانلود خودکار مخفی Coil» (خطوط `1950–1960`):**
   - کد فعلی (اشتباه):
     ```kotlin
     var userTappedReveal by remember(safeMediaUrl) { mutableStateOf(false) }
     val canAutoDownloadImg =
       isImage && NetworkPolicyHelper.shouldAutoDownloadImage(downloadPrefs, networkType, media.sizeBytes)
     val isRevealed = downloadedRecord != null || userTappedReveal || canAutoDownloadImg
     ```
   - کد اصلاح‌شده (دقیقاً مثل تلگرام):
     ```kotlin
     val canAutoDownloadImg =
       isImage && NetworkPolicyHelper.shouldAutoDownloadImage(downloadPrefs, networkType, media.sizeBytes)
     // A photo is ONLY shown clearly when it is actually downloaded locally (or is an inline data: URI).
     // NEVER fetch the full remote image URL directly inside AsyncImage before download!
     val isInlineDataUri = remember(safeMediaUrl) { safeMediaUrl.startsWith("data:image/", ignoreCase = true) }
     val isRevealed = (downloadedRecord != null && localFile != null) || isInlineDataUri
     ```
   - **اگر کاربر خودش در تنظیمات، «دانلود خودکار تصاویر» را روشن کرده بود (`canAutoDownloadImg == true`)**:
     - به جای اینکه `AsyncImage` مخفیانه و بدون ذخیره در `CardinalDownloadManager` کل عکس را لود کند، یک `LaunchedEffect` کنترل‌شده بگذارید که در صورت `isImage && canAutoDownloadImg && !isRevealed && !isDownloading && failedInfo == null`، خودش `downloadManager.download(...)` را شروع کند!
     - به این ترتیب:
       - اگر دانلود خودکار خاموش باشد (حالت پیش‌فرض): عکس در حالت **تار + دایره دانلود + حجم فایل** می‌ماند و **۰ بایت از عکس اصلی مصرف نمی‌شود** تا وقتی کاربر خودش روی آن ضربه بزند!
       - اگر دانلود خودکار روشن باشد: تا لحظه تمام شدن دانلود، **پیش‌نمایش تار + حلقه درصد پیشرفت** نشان داده می‌شود و به محض اتمام، در `CardinalDownloadManager` ذخیره و واضح نمایش داده می‌شود (و در ورود مجدد به چت هم صفر فلاش خواهد داشت!).

2. **حذف کامل `safeMediaUrl` از `modelData` در شاخه `isImage` (`if (isRevealed)`) وقتی `localFile != null` است:**
   - چون `isRevealed` دیگر فقط وقتی `localFile != null || isInlineDataUri` است `true` می‌شود، شاخه `if (isRevealed)` همیشه از فایل دانلودشده لوکال (`localFile`) خوانده می‌شود — **تضمین ۱۰۰٪ که هیچ عکس دانلودنشده‌ای ناخواسته از اینترنت دانلود نمی‌شود!**

3. **دریافت خودکار میکرو-تامبنیل ~۵۰۰ بایتی برای عکس‌ها و گیف‌های قدیمی بدون `thumb`:**
   - داخل `LinkMediaCard`، یک state محلی سبک برای `fetchedThumb` اضافه کنید:
     ```kotlin
     var fetchedThumb by remember(safeMediaUrl, media.thumb) {
       mutableStateOf(
         media.thumb?.takeIf { it.startsWith("data:image/", ignoreCase = true) }
           ?: BlurredThumbBitmapCache.getRawThumb(safeMediaUrl)
       )
     }
     var fetchedRatio by remember(safeMediaUrl) { mutableFloatStateOf(0f) }
     val effectiveThumb = media.thumb?.takeIf { it.startsWith("data:image/", ignoreCase = true) } ?: fetchedThumb

     LaunchedEffect(messageId, safeMediaUrl, effectiveThumb, isRevealed, isImage, isGif, isVideoGif) {
       val isEligibleForServerThumb =
         (isImage || (isGif && !isVideoGif)) &&
           !isRevealed &&
           effectiveThumb.isNullOrBlank() &&
           messageId != null &&
           messageId > 0L
       if (isEligibleForServerThumb) {
         val res = RemoteMicroThumbFetcher.fetchIfNeeded(
           context = context,
           repo = app.repository,
           msgId = messageId,
           mediaUrl = safeMediaUrl,
         )
         if (res != null) {
           if (!res.thumb.isNullOrBlank()) fetchedThumb = res.thumb
           if (res.width != null && res.height != null && res.width > 0 && res.height > 0) {
             fetchedRatio = res.width.toFloat() / res.height.toFloat()
           }
         }
       }
     }
     ```
   - `effectiveThumb` را به تمام فراخوانی‌های `BlurredMediaBackdrop(thumbDataUri = effectiveThumb, ...)` پاس دهید و `fetchedRatio` را هم در `resolvedRatio` / `resolvedGifRatio` لحاظ کنید تا حتی عکس‌های قدیمی هم به محض دریافت میکرو-تامبنیل ~۵۰۰ بایتی، هم **تار واقعی** و هم **ابعاد دقیق** بگیرند!

4. **بهبود UX کلیک روی عکس دانلودنشده (`isImage` شاخه `else`):**
   - روی دایره وسط، هنگام دانلود نشدن آیکون دانلود (`Icons.Rounded.Download`) + زیرش نمایش حجم فایل (مثلاً `1.4 MB`) و در گوشه بالا فرمت (`JPG`) و متن کوتاه و واضح (یا فقط آیکون تمیز تلگرامی) نمایش داده شود.
   - هنگام کلیک، `startDownloadAndMaybeOpen(false)` اجرا شود و حین دانلود، دایره پیشرفت روی همان **پیش‌نمایش تار** بچرخد و دکمه `Close` وسط دایره امکان لغو دانلود را بدهد.

---

### گام ۴: کوچک‌تر کردن میکرو-تامبنیل (~۳۵۰–۸۰۰ بایت) و بلور ابری نرم‌تر شبیه تلگرام

1. در **`app/src/main/java/com/example/data/media/MediaThumbnailGenerator.kt`**:
   - مقدارهای زیر را کاهش دهید تا هر میکروتصویر واقعاً فقط در حد چندصد بایت باشد:
     ```kotlin
     private const val TARGET_THUMB_EDGE_PX = 24
     private const val JPEG_QUALITY = 42
     private const val MAX_ENCODED_BYTES = 4096
     ```

2. در **`app/src/main/java/com/example/data/media/MediaPreviewCaches.kt`**:
   - در `BlurredThumbBitmapCache.applyFastStackBlur`:
     - تعداد پاس‌های BoxBlur را از `repeat(2)` به **`repeat(3)`** افزایش دهید (۳ پاس BoxBlur از نظر ریاضی معادل Gaussian Blur واقعی و کاملاً نرم بدون مربع‌های پیکسلی است و روی `64×64` همچنان زیر `0.35ms` طول می‌کشد!) و پیش‌فرض `radius = 4` بگذارید.
   - در `BlurredMediaBackdrop` (`CardinalComponents.kt:3382`):
     - `filterQuality = FilterQuality.High` قرار دهید تا upscale تصویر `64×64` بلورشده به `256dp` کاملاً مخملی، یکنواخت و عین تلگرام باشد.
     - `scrimAlpha = 0.22f` (کمی روشن‌تر از `0.28f` تا رنگ‌ها و فرم تار عکس پشت دایره دانلود واضح‌تر و جذاب‌تر دیده شوند).

---

### گام ۵: ارتقای نسخه و تست‌ها

1. در **`app/build.gradle.kts`**:
   - `versionCode = 485`
   - `versionName = "4.8.5"`
2. در **`app/src/test/java/com/example/MediaV484Test.kt`** (یا تست جدید `MediaV485Test.kt`):
   - تست کنید که `DownloadPreferences().autoDownloadImagesWifi == false` و `autoDownloadMobileData == false`.
   - تست کنید `MediaThumbResponseDto` با Moshi به‌درستی parse می‌شود.
   - تست کنید `applyFastStackBlur` با ۳ پاس روی بیت‌مپ کوچک بدون خطا اجرا می‌شود.

---

## ✅ معیارهای پذیرش نهایی (Acceptance Criteria)

1. وقتی کاربر عکس جدیدی دریافت می‌کند (یا گفتگوی قدیمی دارای عکس را باز می‌کند) و آن عکس را هنوز دانلود نکرده است:
   - در تب Network / لاگ OkHttp، **هیچ درخواستی به لینک کامل عکس (`media.url`) ارسال نمی‌شود**!
   - برای عکس‌های جدید: **۰ درخواست اضافه** (میکروتصویر `24px` ~۵۰۰ بایتی همراه خود JSON پیام آمده است).
   - برای عکس‌های قدیمی بدون `thumb`: فقط یک درخواست سبک `GET /api/v1/media/thumb?msg_id=...&format=json` (~۷۰۰ بایت!) ارسال و روی دیسک کش می‌شود.
2. کاربر روی هر عکس دانلودنشده، **پیش‌نمایش تارِ واقعی و نرمِ خود عکس** + دکمه دانلود و حجم فایل را می‌بیند.
3. به محض ضربه زدن روی عکس تار، دانلود فایل اصلی با نمایش درصد پیشرفت روی همان پیش‌نمایش تار انجام می‌شود و پس از اتمام، تصویر کامل و واضح با همان ابعاد دقیق (بدون پرش و بدون فلاش در ورود مجدد به چت) نمایش داده می‌شود.
4. خود فرستنده پس از ارسال عکس، فایلش از طریق `registerPreDownloadedFile` محلی ثبت شده و واضح نمایش داده می‌شود، در حالی که گیرنده ابتدا نسخه تار دانلودنشده را می‌بیند.
5. بیلد تمیز با `versionCode = 485` و `versionName = "4.8.5"` بدون خطا انجام می‌شود.
