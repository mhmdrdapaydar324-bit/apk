# پرامپت مهندسی ارتقای اپلیکیشن اندروید کاردینال — نسخه `v4.8.6` (`versionCode = 486`)

> **مبنای سورس فعلی:** مخزن `https://github.com/mhmdrdapaydar324-bit/apk` — کامیت `bf54f3a` (`versionName = "4.8.5"`, `versionCode = 485`)  
> **هماهنگ با نسخه جدید سرور و وب:** Cardinal Messenger Web + PHP API **`v3.24.0`** (پشتیبانی کامل از `GET` و `POST /api/v1/media/thumb` برای عکس، گیف تصویری/ویدیویی و ویدیو + ذخیره `thumb`/`width`/`height` در `user_saved_gifs`)

---

## 🎯 اهداف دقیق این نسخه (`v4.8.6`)

### ۱) حذف کامل فضای خالی سمت چپ عکس و سایر رسانه‌ها هنگام داشتن متن (کپشن) یا Reply / Forward
- **علت مشکل فعلی در `bf54f3a`:**
  - در `ChatDetailScreen.kt` (حوالی خطوط `5064–5315`)، کانتینر `Column` داخلی حباب پیام دارای `Modifier.widthIn(min = 48.dp, max = effectiveMaxWidth)` است (که معمولاً `300dp–340dp` است).
  - در حالی که در `CardinalComponents.kt`، کارت‌های تصویر (`imgBoxSize`)، ویدیو (`videoBoxSize`) و گیف (`gifBoxSize`) با `computeTelegramMediaBoxSize(..., maxWidth = 256.dp, minWidth = 128.dp)` عرض ثابت بین `128dp` تا `256dp` می‌گیرند (مثلاً عکس عمودی `180dp`).
  - وقتی پیام **کپشن (متن)** یا **Reply / Forward** طولانی‌تر از عرض رسانه دارد، `RichMessageText` عرض حباب را تا `effectiveMaxWidth` (~`320dp`) باز می‌کند اما رسانه با عرض `180dp`–`256dp` در چیدمان RTL به سمت راست می‌چسبد و **سمت چپ عکس/ویدیو/گیف خالی می‌ماند!**
  - همچنین در `VoiceAndMediaComponents.kt:180`، `VoiceMessageCard` عرض `widthIn(min = 216.dp, max = 280.dp)` دارد که اگر کپشن زیر ویس طولانی‌تر از `280dp` باشد باز سمت چپ ویس خالی می‌ماند.
- **رفتار نهایی مطلوب (دقیقاً مثل تلگرام):**
  - برای پیام‌های دارای رسانه تصویری (**عکس، ویدیو، گیف و پندینگ آپلود تصویری**)، عرض داخلی حباب (`Column`) **دقیقاً قفل روی عرض همان رسانه (`mediaBubbleWidth`)** می‌شود و رسانه نیز `forcedWidth = mediaBubbleWidth` (عرض ۱۰۰٪ پرکننده کادر) می‌گیرد تا **متن کپشن دقیقاً به عرض خود عکس/ویدیو/گیف بشکند** و **صفر پیکسل فضای خالی سمت چپ رسانه وجود نداشته باشد!**
  - برای اینکه هنگام داشتن کپشن (یا Reply / Forward / نام فرستنده) حباب عکس‌های خیلی باریک/عمودی بیش از حد باریک نشود، هنگام داشتن کپشن یا هدر، `minWidth` کادر رسانه به **`224.dp`** و `maxWidth` به **`effectiveContentMaxWidth.coerceAtMost(276.dp)`** ارتقا می‌یابد.
  - برای **فایل (`isFileMode`)** و **ویس (`VoiceMessageCard`)**: هر دو کارت `fillMaxWidth()` می‌گیرند و عرض حبابشان روی `min(effectiveMaxWidth, 290.dp)` مهار می‌شود تا در هر طول کپشنی هیچ فضای خالی در کنار کارت باقی نماند.

### ۲) پیش‌نمایش تامبنیل تار (`Blurred Micro-Thumbnail`) برای **GIF** (هم `image/gif` و هم `video/mp4`) و **Video**
- **علت نداشتن پیش‌نمایش GIF و Video در `bf54f3a`:**
  1. **باگ تشخیص نوع GIF در `ChatViewModel.kt:1875`:**
     ```kotlin
     val isVideoPreview =
       uploadState.mimeType?.startsWith("video/", ignoreCase = true) == true ||
         uploadState.sendAsGif || ...
     ```
     هر زمان `sendAsGif == true` بود حتی برای فایل‌های `.gif` تصویری (`image/gif`) اشتباهاً `MediaMetadataRetriever` صدا زده می‌شد که برای فایل GIF fail می‌کرد و `thumb = null` برمی‌گرداند!
  2. **محدودیت `CardinalComponents.kt:1981`:**
     `isEligibleForServerThumb` فقط شامل `(isImage || (isGif && !isVideoGifFlag))` بود؛ یعنی **تمام ویدیوها (`isVideo`)** و **تمام گیف‌های ویدیویی (`isVideoGifFlag`)** هرگز از `GET /api/v1/media/thumb` تامبنیل درخواست نمی‌کردند!
  3. **کمبود استخراج فریم ویدیو در `MediaThumbnailGenerator.kt:105`:** روی برخی کدک‌های MP4/MOV/WebM، فریم در `200_000L` با `OPTION_CLOSEST_SYNC` برنمی‌گشت یا خالی بود.
  4. **نبود `thumb`/`width`/`height` در `GifItem` (`CardinalGifRepository.kt`), `SavedGifDto`, `SaveGifRequest` و `sendGifMessage()` (`ChatViewModel.kt:1417`):** پس از بستن و باز کردن مجدد اپ، ارسال گیف از پنل «گیف‌های من» بدون تامبنیل (`null`) ارسال می‌شد!
  5. **ویدیوها و گیف‌های قدیمی بدون `thumb` روی سرورهای بدون `ffmpeg`:** وقتی کاربری برای اولین بار یک ویدیو یا گیف قدیمی بدون `thumb` را دانلود/باز می‌کند، کلاینت می‌تواند فریم `24px` (~۵۰۰ بایت) را از فایل لوکال استخراج و با Endpoint جدید سرور `POST /api/v1/media/thumb` (write-once) ثبت کند تا هم خودش و هم سایر اعضای چت از آن لحظه پیش‌نمایش تار آن ویدیو/گیف را ببینند!

---

## ⚠️ قوانین غیرقابل تغییر
- به `signingConfigs`، `applicationId` و `buildTypes` در `app/build.gradle.kts` دست نزنید؛ فقط `versionCode = 486` و `versionName = "4.8.6"` را آپدیت کنید.
- به منطق عدم دانلود خودکار عکس (`autoDownloadImagesWifi = false`) و `RemoteMicroThumbFetcher` (از `bf54f3a`) آسیب نزنید.

---

## 🛠️ تغییرات خط‌به‌خط مورد نیاز

### گام ۱: یکپارچه‌سازی کامل سایزبندی حباب پیام و رسانه (حذف فضای خالی سمت چپ)

#### ۱-الف) ارتقای `computeTelegramMediaBoxSize` در `app/src/main/java/com/example/data/media/MediaPreviewCaches.kt`
تابع `computeTelegramMediaBoxSize` (خط `26`) را به‌صورت زیر ارتقا دهید تا حالت **دارای کپشن/هدر (`hasCaptionOrHeader`)** عرض مینیمم زیبا و تلگرامی داشته باشد و برای همه رسانه‌های بصری یکسان محاسبه شود:
```kotlin
fun computeTelegramMediaBoxSize(
  aspectRatio: Float?,
  maxWidth: Dp = 264.dp,
  maxHeight: Dp = 320.dp,
  minWidth: Dp = 144.dp,
  minHeight: Dp = 112.dp,
  defaultRatio: Float = 4f / 3f,
  hasCaptionOrHeader: Boolean = false,
): MediaBoxSize {
  val effectiveMinW =
    if (hasCaptionOrHeader) maxOf(minWidth, 224.dp).coerceAtMost(maxWidth)
    else minWidth.coerceAtMost(maxWidth)
  val rawRatio = (aspectRatio?.takeIf { it.isFinite() && it > 0.05f } ?: defaultRatio)
  // Prevent ultra-tall portrait photos from collapsing narrower than caption width
  val minAllowedRatio = if (hasCaptionOrHeader) 0.68f else 0.50f
  val clampedRatio = rawRatio.coerceIn(minAllowedRatio, 2.30f)
  var w = maxWidth
  var h = w / clampedRatio
  if (h > maxHeight) {
    h = maxHeight
    w = h * clampedRatio
  }
  if (w < effectiveMinW) {
    w = effectiveMinW
    h = (w / clampedRatio).coerceAtMost(maxHeight)
  }
  if (h < minHeight) {
    h = minHeight
    w = (h * clampedRatio).coerceAtMost(maxWidth)
  }
  return MediaBoxSize(width = w, height = h)
}
```

#### ۱-ب) قفل کردن عرض حباب پیام و رسانه در `app/src/main/java/com/example/ui/screens/ChatDetailScreen.kt` (حوالی خطوط `5050–5320`)
1. درست بالای `Column(...)` داخل حباب پیام (حوالی خط `5055`)، وضعیت رسانه و عرض دقیق حباب را محاسبه کنید:
   ```kotlin
   val bubbleInnerMaxWidth = (effectiveMaxWidth - 22.dp).coerceAtLeast(180.dp)
   val isVisualPendingUpload =
     pendingUpload != null &&
       (pendingUpload.messageType == "image_link" ||
         pendingUpload.messageType == "video_link" ||
         pendingUpload.messageType == "gif_link" ||
         pendingUpload.isGif)
   val mediaDto = message.media
   val isVisualMediaBubble =
     isVisualPendingUpload ||
       (mediaDto != null &&
         !mediaDto.isAudioOrVoice &&
         !mediaDto.type.equals("file", ignoreCase = true))
   val isAttachmentBubble =
     !isVisualMediaBubble &&
       (pendingUpload != null || mediaDto != null)
   val hasCaptionOrHeader =
     !message.body.isNullOrBlank() ||
       message.replyTo != null ||
       message.forwardedFrom != null ||
       (showGroupAvatarSlot && isFirstInGroup && message.sender != null)

   val lockedVisualMediaWidth: Dp? =
     if (isVisualMediaBubble) {
       val cappedMaxW = bubbleInnerMaxWidth.coerceAtMost(276.dp)
       if (isVisualPendingUpload) {
         cappedMaxW
       } else {
         val safeUrlForRatio =
           remember(mediaDto?.url) {
             mediaDto?.url?.let { Formatters.resolveMediaUrl(it) ?: it }.orEmpty()
           }
         val localPathForRatio = downloadedRecordOverride?.localPath
         val localFileForRatio =
           remember(localPathForRatio) {
             localPathForRatio?.let { File(it) }?.takeIf { it.exists() }
           }
         val isVidLike =
           mediaDto?.type.equals("video", ignoreCase = true) ||
             mediaDto?.mime?.lowercase()?.startsWith("video/") == true
         val knownRatio =
           remember(safeUrlForRatio, mediaDto?.width, mediaDto?.height, localFileForRatio?.absolutePath, isVidLike) {
             if (mediaDto != null && safeUrlForRatio.isNotBlank()) {
               MediaAspectRatioCache.resolveSyncRatio(
                 url = safeUrlForRatio,
                 media = mediaDto,
                 localFile = localFileForRatio,
                 isVideo = isVidLike,
               )
             } else null
           }
         computeTelegramMediaBoxSize(
           aspectRatio = knownRatio,
           maxWidth = cappedMaxW,
           maxHeight = 320.dp,
           minWidth = if (isVidLike || mediaDto?.isGifMedia == true) 156.dp else 144.dp,
           minHeight = 112.dp,
           defaultRatio = 4f / 3f,
           hasCaptionOrHeader = hasCaptionOrHeader,
         ).width
       }
     } else {
       null
     }
   ```
2. در `Column(...)` داخلی حباب پیام (خط `5064`):
   - وقتی `lockedVisualMediaWidth != null` است، روی `Column` مقدار **`Modifier.width(lockedVisualMediaWidth)`** اعمال شود!
   - وقتی `isAttachmentBubble` است (فایل یا ویس): عرض `Column` را روی `Modifier.widthIn(min = 224.dp, max = bubbleInnerMaxWidth.coerceAtMost(292.dp))` و در صورت داشتن کپشن/ریپلای یا ویس روی `Modifier.width(bubbleInnerMaxWidth.coerceAtMost(284.dp))` قفل کنید تا کارت فایل و ویس همیشه ۱۰۰٪ عرض حباب را پر کنند!
   - وقتی `lockedVisualMediaWidth != null` است، به `LinkMediaCard(...)` پارامترهای جدید زیر را پاس دهید:
     ```kotlin
     forcedWidth = lockedVisualMediaWidth,
     hasCaptionOrHeader = hasCaptionOrHeader,
     ```
   - همچنین `RichMessageText` (متن کپشن) داخل همان `Column` قرار دارد، بنابراین وقتی `Column` عرض `lockedVisualMediaWidth` دارد، کپشن **دقیقاً به اندازه عرض عکس/ویدیو/گیف wrap می‌شود** و در نتیجه **سمت چپ عکس حتی ۱ پیکسل فضای خالی نمی‌ماند!**

#### ۱-ج) اعمال `forcedWidth` و `hasCaptionOrHeader` در `LinkMediaCard`, `UploadingMediaBubbleCard` و `VoiceMessageCard`
1. در **`app/src/main/java/com/example/ui/components/CardinalComponents.kt`**:
   - به امضای `LinkMediaCard(...)` (خط `1849`) دو پارامتر اختیاری با مقدار پیش‌فرض اضافه کنید (تا بقیه فراخوانی‌ها مانند `ChatInfoScreen.kt` نشکنند):
     ```kotlin
     forcedWidth: Dp? = null,
     hasCaptionOrHeader: Boolean = false,
     ```
   - در هر سه شاخه **`isGif`** (خط `2078`)، **`isImage`** (خط `2489`) و **`isVideo`** (خط `2798`):
     - `maxWidth = forcedWidth ?: 264.dp` و `hasCaptionOrHeader = hasCaptionOrHeader` را به `computeTelegramMediaBoxSize(...)` پاس دهید.
     - اگر `forcedWidth != null` باشد، عرض باکس دقیقاً **`width = forcedWidth`** و ارتفاع **`height = (forcedWidth / clampedRatio).coerceIn(112.dp, 320.dp)`** باشد (به جای اینکه عرضِ `computeTelegramMediaBoxSize` کوچک‌تر از `forcedWidth` بشود و سمت چپش خالی بماند!) و برای تصویر/ویدیو/گیف درون باکس همیشه `ContentScale.Crop` حفظ شود تا هیچ نوار خالی (letterbox) در چپ یا راست عکس ایجاد نشود!
   - در **`UploadingMediaBubbleCard`** (خط `1500`):
     - شرط `isVisual` را به `uploadState.messageType == "image_link" || uploadState.messageType == "video_link" || uploadState.messageType == "gif_link" || uploadState.isGif` گسترش دهید تا حین آپلود گیف نیز پیش‌نمایش تصویری تمام‌عرض (`fillMaxWidth()`) نمایش داده شود.
2. در **`app/src/main/java/com/example/ui/components/VoiceAndMediaComponents.kt`** (خط `180`):
   - `modifier.widthIn(min = 216.dp, max = 280.dp)` را به **`modifier.fillMaxWidth().widthIn(min = 216.dp)`** تغییر دهید تا کارت پیام صوتی در کنار کپشن یا بدون کپشن همیشه ۱۰۰٪ عرض حباب را پر کند و فضای خالی سمت چپ نداشته باشد.

---

### گام ۲: پیش‌نمایش تامبنیل تار (`Blurred Micro-Thumbnail`) برای **GIF** و **Video**

#### ۲-الف) اصلاح باگ تشخیص نوع GIF در `ChatViewModel.kt` (`app/src/main/java/com/example/ui/viewmodel/ChatViewModel.kt`, خط `1873`)
کد فعلی (باگ‌دار برای `.gif` تصویری):
```kotlin
val isVideoPreview =
  uploadState.mimeType?.startsWith("video/", ignoreCase = true) == true ||
    uploadState.sendAsGif ||
    uploadState.messageType.equals("video_link", ignoreCase = true) ||
    uploadState.extension.lowercase(Locale.US) in setOf("mp4", "webm", "mov", "mkv", "m4v")
```
را به نسخه دقیق زیر اصلاح کنید:
```kotlin
val extLow = uploadState.extension.lowercase(Locale.US)
val mimeLow = uploadState.mimeType?.lowercase(Locale.US).orEmpty()
val isClassicImageGif = mimeLow == "image/gif" || extLow == "gif"
val isVideoPreview =
  !isClassicImageGif &&
    (mimeLow.startsWith("video/") ||
      uploadState.messageType.equals("video_link", ignoreCase = true) ||
      extLow in setOf("mp4", "webm", "mov", "mkv", "m4v", "3gp") ||
      (uploadState.sendAsGif && !mimeLow.startsWith("image/")))
```
به این ترتیب برای فایل `.gif` واقعی با `BitmapFactory` فریم اول استخراج می‌شود، و برای ویدیو و گیف MP4 با `MediaMetadataRetriever`!

#### ۲-ب) ارتقای `MediaThumbnailGenerator.kt` (`app/src/main/java/com/example/data/media/MediaThumbnailGenerator.kt`)
1. در `extractVideoMeta(...)`:
   - به جای یک تک فراخوانی `getFrameAtTime(200_000L, OPTION_CLOSEST_SYNC)` که روی برخی فایل‌های MP4/WebM `null` می‌دهد، زنجیره مطمئن زیر را پیاده‌سازی کنید:
     - روی Android API 27+ (`Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1`): ابتدا `retriever.getScaledFrameAtTime(200_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 160, 160)` و در صورت `null` بودن، `retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST, 160, 160)` و سپس `retriever.getFrameAtTime(-1L)`.
     - روی API پایین‌تر: `getFrameAtTime(200_000L, OPTION_CLOSEST_SYNC) ?: getFrameAtTime(0L, OPTION_CLOSEST) ?: getFrameAtTime(-1L)`.
   - اگر `origW` یا `origH` صفر بود، از ابعاد واقعی `frame` (یا در صورت استفاده از `getScaledFrameAtTime` از `METADATA_KEY_VIDEO_WIDTH/HEIGHT`) بخوانید.
2. افزودن متد کمکی `extractFromFile(file: File, isVideo: Boolean): MediaPreviewMeta`:
   - برای استخراج میکرو-تامبنیل `24px` (~۵۰۰ بایت) از فایل دانلودشده محلی (`MediaMetadataRetriever.setDataSource(file.absolutePath)` برای ویدیو/گیف MP4 و `BitmapFactory.decodeFile` برای عکس/گیف تصویری) جهت پر کردن تامبنیل ویدیوها و گیف‌های قدیمی پس از اولین دانلود!

#### ۲-ج) باز کردن دریافت و ثبت میکرو-تامبنیل از سرور برای **Video** و **همه GIFها**
1. در **`app/src/main/java/com/example/data/model/ApiModels.kt`**:
   - اضافه کردن Request/Response برای ثبت تامبنیل write-once روی سرور (`POST /api/v1/media/thumb`):
     ```kotlin
     @JsonClass(generateAdapter = true)
     data class SaveMediaThumbRequest(
       @Json(name = "msg_id") val msgId: Long,
       val thumb: String? = null,
       val width: Int? = null,
       val height: Int? = null,
     )
     ```
   - در **`SavedGifDto`** و **`SaveGifRequest`** (حوالی خطوط `1350–1396`): فیلدهای اختیاری زیر را اضافه کنید:
     ```kotlin
     val thumb: String? = null,
     val width: Int? = null,
     val height: Int? = null,
     ```
2. در **`app/src/main/java/com/example/data/remote/CardinalApiService.kt`**:
   ```kotlin
   @POST("media/thumb")
   suspend fun saveMediaThumb(
     @Body body: SaveMediaThumbRequest,
   ): Response<ApiEnvelope<MediaThumbResponseDto>>
   ```
3. در **`app/src/main/java/com/example/data/repository/CardinalRepository.kt`**:
   ```kotlin
   suspend fun saveMediaMicroThumb(
     msgId: Long,
     thumb: String?,
     width: Int?,
     height: Int?,
   ): ApiResult<MediaThumbResponseDto> =
     safeCall {
       api.saveMediaThumb(
         SaveMediaThumbRequest(msgId = msgId, thumb = thumb, width = width, height = height)
       )
     }
   ```
4. در **`app/src/main/java/com/example/ui/components/CardinalComponents.kt`** (حوالی خطوط `1979–2005`):
   - شرط `isEligibleForServerThumb` را برای **هر سه نوع تصویر، ویدیو و تمام گیف‌ها (چه `image/gif` و چه `video/mp4`)** باز کنید:
     ```kotlin
     LaunchedEffect(messageId, safeMediaUrl, effectiveThumb, isRevealed, isImage, isVideo, isGif) {
       val isEligibleForServerThumb =
         (isImage || isVideo || isGif) &&
           effectiveThumb.isNullOrBlank() &&
           messageId != null &&
           messageId > 0L &&
           (!isRevealed || isVideo || isGif)
       if (isEligibleForServerThumb) {
         val res =
           RemoteMicroThumbFetcher.fetchIfNeeded(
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
   - **استخراج و ثبت خودکار تامبنیل پس از دانلود فایل محلی ویدیو یا گیف بدون `thumb`:**
     یک `LaunchedEffect(localFile?.absolutePath, messageId, effectiveThumb, isVideo, isGif, isVideoGifFlag)` اضافه کنید:
     - اگر `localFile != null && effectiveThumb.isNullOrBlank() && (isVideo || isGif || isImage)` بود:
       - در `withContext(Dispatchers.IO)` متد `MediaThumbnailGenerator.extractFromFile(localFile, isVideo = isVideo || isVideoGifFlag)` را صدا بزنید.
       - اگر `meta.thumbDataUri != null` شد:
         1. `fetchedThumb = meta.thumbDataUri` و `BlurredThumbBitmapCache.putRawThumb(safeMediaUrl, meta.thumbDataUri)` و ذخیره در کش دیسک `micro_thumbs/${messageId}.txt`!
         2. اگر `meta.width != null && meta.height != null` بود: `MediaAspectRatioCache.putDimensions(safeMediaUrl, meta.width, meta.height)` و `fetchedRatio = meta.width.toFloat() / meta.height.toFloat()`.
         3. اگر `messageId != null && messageId > 0L` بود، یک بار در پس‌زمینه `app.repository.saveMediaMicroThumb(messageId, meta.thumbDataUri, meta.width, meta.height)` را صدا بزنید تا روی سرور نیز کش شود و بقیه اعضای چت از آن پس پیش‌نمایش تار را ببینند!
   - **نمایش بهتر دایره وسط در شاخه GIF دانلودنشده (`CardinalComponents.kt:2135`):**
     - `scrimAlpha = 0.20f` بگذارید تا پیش‌نمایش تار گیف پشت دکمه دانلود شفاف‌تر و جذاب‌تر دیده شود.
   - **حفظ `thumb`, `width`, `height` در `GifItem` (`CardinalGifRepository.kt`) و `sendGifMessage()` (`ChatViewModel.kt:1393`):**
     - فیلدهای `val thumb: String? = null`, `val width: Int? = null`, `val height: Int? = null` را به `GifItem` اضافه کرده و در سریال‌سازی JSON فایل `saved_gifs_v2.json` و مپینگ `SavedGifDto <-> GifItem` و `SaveGifRequest` ذخیره و بازیابی کنید.
     - در `ChatViewModel.kt`: هنگام `saveGifAndSync(...)` (خط `1966`) و هنگام `sendGifMessage(...)` (خط `1417`) مقدار `mediaThumb = gif.thumb ?: BlurredThumbBitmapCache.getRawThumb(cleanUrl)`, `mediaWidth = gif.width`, `mediaHeight = gif.height` را ارسال کنید!
     - همچنین در `CardinalComponents.kt` هنگام ذخیره گیف با دکمه ⭐ (`saveGifAndSync`) مقدار `thumb = effectiveThumb`, `width = media.width`, `height = media.height` را پاس دهید!

---

### گام ۳: ارتقای نسخه و تست‌های واحد

1. در **`app/build.gradle.kts`**:
   - `versionCode = 486`
   - `versionName = "4.8.6"`
2. افزودن تست واحد **`app/src/test/java/com/example/MediaV486Test.kt`**:
   - تست `computeTelegramMediaBoxSize` با `hasCaptionOrHeader = true` روی عکس عمودی (`9:16`) و اطمینان از اینکه `width >= 224.dp` است و هیچ‌وقت حباب باریک یا نامتقارن تولید نمی‌شود.
   - تست parse شدن `SaveMediaThumbRequest` و `SavedGifDto` با فیلدهای `thumb`, `width`, `height`.

---

## ✅ معیارهای پذیرش نهایی (Acceptance Criteria)

1. ارسال **عکس + متن** (چه عکس عمودی، چه مربعی، چه افقی و چه متن کوتاه یا بسیار طولانی): حباب پیام دقیقاً هم‌عرض عکس است و **هیچ فضای خالی در سمت چپ عکس** داخل کادر پیام دیده نمی‌شود (و نه نوار سیاه letterbox در کنار عکس).
2. ارسال **ویدیو + متن**، **گیف + متن**، **فایل + متن** و **ویس + متن**: همگی بدون فضای خالی اضافه در سمت چپ کارت رندر می‌شوند.
3. ارسال **گیف جدید** (چه `.gif` و چه ویدیو با گزینه ارسال به‌عنوان گیف `.mp4`) و **ویدیوی جدید**: گیرنده قبل از دانلود، **پیش‌نمایش تار واقعی (~۵۰۰ بایتی) فریم اول ویدیو یا گیف** را به همراه ابعاد دقیق می‌بیند (با ۰ بایت دانلود از فایل کامل!).
4. ارسال مجدد گیف از پنل **گیف‌های ذخیره‌شده** نیز همراه با `thumb` و ابعاد واقعی ارسال می‌شود.
5. برای ویدیوها و گیف‌های قدیمی بدون `thumb`: اول از `GET /api/v1/media/thumb` چک می‌شود و به محض دانلود اولین بار توسط هر عضو، تامبنیل `24px` لوکال ساخته و با `POST /api/v1/media/thumb` کش می‌شود تا سایر کاربران هم پیش‌نمایش تار آن را ببینند.
6. بیلد بدون خطا با `versionCode = 486` و `versionName = "4.8.6"`.
