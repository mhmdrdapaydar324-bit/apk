# پرامپت جامع اصلاح و ارتقای نسخه اندروید کاردینال (v3.7.4)
### ارسال ویدیوهای زیر ۲۰ ثانیه به عنوان گیف، ذخیره و ارسال مجدد گیف‌ها بدون مصرف حجم اینترنت (Zero-Reupload + سینک سرور)، تنظیم پخش خودکار گیف‌ها و پیش‌نمایش کامل عکس‌ها بدون بریدگی (Zero-Crop)

> **مخزن هدف:** `https://github.com/mhmdrdapaydar324-bit/apk` (مبتنی بر کامیت فعلی `4c71406` — نسخه `3.7.3`)
> **نسخه خروجی:** `versionCode = 374` / `versionName = "3.7.4"`
> **زبان و فناوری:** ۱۰۰٪ Kotlin + Jetpack Compose + Retrofit/OkHttp + Coil (`coil-compose`, `coil-gif`, `coil-video`) — بدون هیچ وابستگی پایتون.
> **قانون برندینگ:** هیچ نام یا دامنه سرویس آپلود شخص ثالثی در پیام‌ها، Toastها یا UI کاربر نمایش داده نشود.
> **توجه:** در کامیت `4c71406` فایل پرامپت قبلی (`Cardinal-Android-GIF-Preview-UX-Prompt-v3.7.3_72fc4f6b.md`) در ریشه مخزن ذخیره شده بود؛ در صورت تمایل می‌توان آن فایل یادداشت را حذف کرد تا مخزن تمیز بماند.

---

## خلاصه دقیق اشتباهات یافته‌شده در کامیت `4c71406` و اصلاحات الزامی `v3.7.4`

| # | مشکل در کامیت `4c71406` | اصلاح دقیق در `v3.7.4` |
|---|---|---|
| **۱** | نبود گزینه **«ارسال به عنوان گیف»** هنگام انتخاب ویدیوهای کمتر از ۲۰ ثانیه؛ و وجود لیست گیف‌های خارجی هاردکدشده `curatedGifs` (Giphy) در `CardinalGifRepository.kt`. | وقتی کاربر ویدیویی با مدت‌زمان **کمتر از ۲۰ ثانیه (`< 20s`)** انتخاب کرد (و حالت «ارسال به‌صورت فایل» خاموش است)، گزینه واضح **«ارسال به عنوان گیف»** ظاهر شود و در صورت انتخاب، به عنوان گیف بی‌صدا و تکرارشونده ارسال شود. حذف `curatedGifs` خارجی و تمرکز روی گیف‌های واقعی ذخیره‌شده کاربر. |
| **۲** | گیف‌ها فقط در فایل محلی ذخیره می‌شدند، با سرور همگام نبودند، و در گرید پنل گیف برای ویدیو-گیف‌ها (`mp4`/`webm`) فریم پیش‌نمایش درست رندر نمی‌شد. | اتصال به API جدید سرور (`GET/POST /api/v1/gifs`, `POST /api/v1/gifs/delete`) + کش محلی. همه گیرنده‌ها بتوانند هر گیف چت را ذخیره کنند و با یک لمس **بدون دانلود یا آپلود مجدد و با صفر مصرف حجم آپلود (`Zero-Reupload`)** فقط با ارسال URL موجود آن را برای دیگران بفرستند. |
| **۳** | در `CardinalComponents.kt:1518`، گیف‌ها بدون هیچ تنظیمی به اجبار `|| isGif` پخش می‌شدند و هیچ سوییچ «پخش خودکار گیف‌ها» در تنظیمات وجود نداشت. | افزودن تنظیم اختصاصی **«پخش خودکار گیف‌ها» (`autoPlayGifs`)** در `SessionPreferences`، `MainViewModel`، `DownloadsManagerComponents` و `ProfileAndSettingsScreen` و اتصال زنده آن به `LinkMediaCard`. |
| **۴** | در `CardinalComponents.kt:1518, 1715, 1733`: (الف) عکس‌های غیرفایل به‌خاطر `!media.blurByDefault && media.autoDownload` خودکار پیش‌نمایش نشان نمی‌دادند؛ (ب) به دلیل **`ContentScale.Crop`** و `.size(targetWidthPx, targetHeightPx)` و `heightIn(160..280.dp)` عکس‌ها بریده (Crop) می‌شدند و کاربر مجبور بود تمام‌صفحه کند. | (الف) نمایش مستقیم پیش‌نمایش برای تمام عکس‌های غیرفایل بر اساس تنظیم کاربر (پیش‌فرض روشن)؛ (ب) حذف کامل `ContentScale.Crop` و استفاده از **`ContentScale.Fit`** با `Size(targetWidthPx, Dimension.Undefined)` و `heightIn(max = 440.dp)` تا **۱۰۰٪ عکس بدون حتی ۱ پیکسل بریدگی** داخل حباب چت کامل دیده شود بدون نیاز به تمام‌صفحه! |
| **۵** | در `CardinalComponents.kt:2368, 2634`: (الف) `LoopingGifVideoBox` نسبت ابعاد ویدیو را حفظ نمی‌کرد و با استریم مستقیم URL روی برخی لینک‌ها خطا می‌داد یا در هر اسکرول دوباره اینترنت مصرف می‌کرد؛ (ب) `MediaLightboxDialog` برای گیف ویدیویی به جای `LoopingGifVideoBox` از `AsyncImage` استفاده می‌کرد و خراب می‌شد. | (الف) کش دیسکی محلی (`cacheDir/gif_stream_cache/<sha256>.mp4`) با OkHttp + خواندن ابعاد واقعی ویدیو با `setOnVideoSizeChangedListener` و حفظ `aspectRatio` بدون کشیدگی؛ (ب) پخش ویدیو-گیف در `MediaLightboxDialog` با `LoopingGifVideoBox` (`isLooping = true`) و دکمه ذخیره در گیف‌ها. |

---

## بخش ۰ — آپدیت نسخه در `app/build.gradle.kts`

در `app/build.gradle.kts`:
- `versionCode = 374`
- `versionName = "3.7.4"`

---

## بخش ۱ — مدل‌ها و API سرور برای گیف‌های ذخیره‌شده بدون مصرف حجم (`ApiModels.kt`، `CardinalApiService.kt`، `CardinalRepository.kt`)

### ۱.۱ — افزودن فیلد `mediaType` و مدل‌های Saved GIF در `app/src/main/java/com/example/data/model/ApiModels.kt`
1. در `SendMessageRequest` (حدود خط ۱۰۲۶)، فیلد اختیاری `mediaType` را اضافه کن تا سرور هنگام ارسال مجدد گیف ویدیویی بدون آپلود مجدد، نوع دقیق آن (`video` / `image`) را بشناسد:
```kotlin
  @Json(name = "media_type") val mediaType: String? = null,
```
2. در انتهای `ApiModels.kt` مدل‌های زیر را برای همگام‌سازی `/api/v1/gifs` با بک‌اند `v3.6.4` اضافه کن:
```kotlin
@JsonClass(generateAdapter = true)
data class SavedGifDto(
  val id: Long = 0L,
  val url: String,
  val type: String = "video",
  @Json(name = "is_video") val isVideo: Boolean = true,
  val format: String? = null,
  val mime: String? = null,
  @Json(name = "size_bytes") val sizeBytes: Long? = null,
  val filename: String? = null,
  @Json(name = "duration_sec") val durationSec: Double? = null,
  @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class SavedGifsResponse(val gifs: List<SavedGifDto> = emptyList())

@JsonClass(generateAdapter = true)
data class SaveGifResponse(val gif: SavedGifDto? = null)

@JsonClass(generateAdapter = true)
data class SaveGifRequest(
  @Json(name = "media_url") val mediaUrl: String,
  @Json(name = "media_type") val mediaType: String = "video",
  @Json(name = "is_video") val isVideo: Boolean = true,
  val format: String? = null,
  val mime: String? = null,
  @Json(name = "size_bytes") val sizeBytes: Long? = null,
  val filename: String? = null,
  @Json(name = "duration_sec") val durationSec: Double? = null,
)

@JsonClass(generateAdapter = true)
data class DeleteGifRequest(
  val id: Long? = null,
  @Json(name = "media_url") val mediaUrl: String? = null,
)
```

### ۱.۲ — افزودن ۳ Endpoint در `app/src/main/java/com/example/data/remote/CardinalApiService.kt`
```kotlin
  @GET("gifs")
  suspend fun listSavedGifs(): ApiEnvelope<SavedGifsResponse>

  @POST("gifs")
  suspend fun saveGif(@Body body: SaveGifRequest): ApiEnvelope<SaveGifResponse>

  @POST("gifs/delete")
  suspend fun deleteSavedGif(@Body body: DeleteGifRequest): ApiEnvelope<Map<String, Any>>
```

### ۱.۳ — متدهای کمکی در `app/src/main/java/com/example/data/repository/CardinalRepository.kt`
افزودن ۳ متد ساده با الگوی `safeApiCall` موجود در همین فایل:
- `suspend fun listSavedGifs(): ApiResult<List<SavedGifDto>>`
- `suspend fun saveGifToServer(req: SaveGifRequest): ApiResult<SavedGifDto?>`
- `suspend fun deleteSavedGifFromServer(id: Long?, url: String?): ApiResult<Boolean>`

---

## بخش ۲ — تنظیم اختصاصی «پخش خودکار گیف‌ها» (`SessionPreferences.kt`، `MainViewModel.kt`، `DownloadsManagerComponents.kt`، `ProfileAndSettingsScreen.kt`)

### ۲.۱ — در `app/src/main/java/com/example/data/local/SessionPreferences.kt`
1. در `data class DownloadPreferences` (خط ۲۵):
```kotlin
data class DownloadPreferences(
  val autoDownloadImagesWifi: Boolean = true,
  val autoDownloadVoiceWifi: Boolean = true,
  val autoDownloadMobileData: Boolean = false,
  val autoPlayGifs: Boolean = true,
  val autoDownloadMaxMb: Int = 15,
  val retentionDays: Int = 0, // 0 = forever
)
```
2. تعریف کلید جدید:
```kotlin
private val autoPlayGifsKey = booleanPreferencesKey("auto_play_gifs_v1")
```
3. خواندن آن داخل `downloadPreferencesFlow` (`autoPlayGifs = prefs[autoPlayGifsKey] ?: true`) و ذخیره آن هنگام `clearSessionKeepingUiPrefs` (مثل `savedAutoImgWifi` در خطوط ۳۶۳–۳۷۷).
4. افزودن متد:
```kotlin
suspend fun setAutoPlayGifs(enabled: Boolean) {
  context.dataStore.edit { it[autoPlayGifsKey] = enabled }
}
```

### ۲.۲ — در `app/src/main/java/com/example/ui/viewmodel/MainViewModel.kt` (خط ۱۱۹۲)
افزودن متد کنار `setAutoDownloadImagesWifi`:
```kotlin
fun setAutoPlayGifs(enabled: Boolean) {
  viewModelScope.launch { repo.prefs.setAutoPlayGifs(enabled) }
}
```

### ۲.۳ — در `app/src/main/java/com/example/ui/components/DownloadsManagerComponents.kt` (خط ۱۹۴ و ۴۸۵) و `ProfileAndSettingsScreen.kt` (خط ۱۴۲۷)
- به پارامترهای `DownloadsManagerSheet` اضافه کن:
  ```kotlin
  onSetAutoPlayGifs: (Boolean) -> Unit,
  ```
- در بخش تنظیمات دانلود درون‌برنامه‌ای (`Section C`, دقیقاً بعد از `TogglePrefRow` دانلود خودکار تصاویر) اضافه کن:
  ```kotlin
  TogglePrefRow(
    title = "پخش خودکار گیف‌ها (تکرارشونده و بی‌صدا)",
    checked = downloadPrefs.autoPlayGifs,
    onCheckedChange = onSetAutoPlayGifs,
  )
  ```
- در `ProfileAndSettingsScreen.kt:1427` هنگام فراخوانی `DownloadsManagerSheet`:
  ```kotlin
  onSetAutoPlayGifs = { mainViewModel.setAutoPlayGifs(it) },
  ```

---

## بخش ۳ — ویدیوهای کمتر از ۲۰ ثانیه → گزینه «ارسال به عنوان گیف» (`TelegramAttachSheet.kt` و `ChatViewModel.kt`)

### ۳.۱ — در `app/src/main/java/com/example/ui/components/TelegramAttachSheet.kt`
1. امضای `TelegramStyleAttachSheet` (خط ۹۱) را به شکل زیر آپدیت کن:
   ```kotlin
   onEnqueueUploads: (
     uris: List<Uri>,
     caption: String,
     sendAsFile: Boolean,
     sendAsGif: Boolean,
     isSilent: Boolean,
   ) -> Unit,
   ```
   (در تب فایل و تب صوتی، همیشه `sendAsFile = true, sendAsGif = false` پاس داده شود؛ در دوربین عکاسی `sendAsFile = false, sendAsGif = false`).
2. در حالت گالری (`AttachTab.GALLERY`):
   - تعریف state جدید: `var sendGalleryAsGif by remember { mutableStateOf(false) }`.
   - محاسبه دقیق واجدشرایط‌بودن ویدیوی زیر ۲۰ ثانیه از روی `galleryItems` و `selectedGalleryUris`:
     ```kotlin
     val selectedGalleryItems =
       remember(selectedGalleryUris, galleryItems) {
         val byUri = galleryItems.associateBy { it.uri }
         selectedGalleryUris.mapNotNull { byUri[it] }
       }
     val shortVideoCount =
       remember(selectedGalleryItems) {
         selectedGalleryItems.count { it.isVideo && it.durationMs in 1L..19_999L }
       }
     val canSendSelectionAsGif = !sendGalleryAsFile && shortVideoCount > 0
     LaunchedEffect(canSendSelectionAsGif) {
       if (!canSendSelectionAsGif && sendGalleryAsGif) {
         sendGalleryAsGif = false
       }
     }
     ```
   - **نمایش گزینه «ارسال به عنوان گیف» در `GallerySendSelectionBar` (خطوط ۹۷۲–۱۰۳۰):**
     * به پارامترهای `GallerySendSelectionBar` اضافه کن:
       `canSendAsGif: Boolean`, `sendAsGif: Boolean`, `onToggleSendAsGif: () -> Unit`
     * داخل `Row` چیپ‌های بالای کادر کپشن (با `Modifier.horizontalScroll(rememberScrollState())` تا روی صفحه‌های کوچک هرگز از کادر بیرون نزند!):
       وقتی `canSendAsGif == true` باشد، یک `FilterChip` برجسته و بسیار واضح نمایش بده:
       ```kotlin
       if (canSendAsGif) {
         FilterChip(
           selected = sendAsGif,
           onClick = onToggleSendAsGif,
           label = {
             Text(
               text = if (sendAsGif) "ارسال به عنوان گیف ✓" else "ارسال به عنوان گیف",
               fontSize = 11.5.sp,
               fontWeight = if (sendAsGif) FontWeight.Bold else FontWeight.Medium,
             )
           },
           leadingIcon = {
             Icon(
               imageVector = Icons.Rounded.Gif,
               contentDescription = null,
               modifier = Modifier.size(18.dp),
             )
           },
         )
       }
       ```
     * وقتی کاربر روی دکمه ارسال (`onSendClick`) می‌زند:
       ```kotlin
       onEnqueueUploads(queue, cap, asFile, asGif && !asFile, silentNow)
       ```
     * و وقتی کاربر روی `onClearSelection` می‌زند: `sendGalleryAsGif = false` را هم ریست کن.

### ۳.۲ — در `app/src/main/java/com/example/ui/viewmodel/ChatViewModel.kt`
1. در متد `uploadAndSendMedia` / `enqueueOptimisticUploads`:
   - پارامتر `sendAsGif: Boolean = false` را اضافه کن.
   - برای هر `Uri` انتخاب‌شده که ویدیوست و `sendAsGif == true && !sendAsFile`:
     * مدت‌زمان دقیق ویدیو را با `MediaMetadataRetriever` (`METADATA_KEY_DURATION`) بخوان (اگر `<= 0` یا `>= 20_000L` نبود، به عنوان گیف ویدیویی پردازش شود — فقط ویدیوهای `< 20_000L` میلی‌ثانیه به عنوان گیف ارسال شوند؛ اگر در یک انتخاب چندتایی یک عکس هم کنار ویدیو بود، عکس به شکل عکس عادی و ویدیوی زیر ۲۰ ثانیه به عنوان گیف ارسال شود!).
     * پس از آپلود، در `SendMessageRequest`:
       ```kotlin
       messageType = if (isItemGif) "gif_link" else ...,
       mediaType = if (isItemGif && isItemVideo) "video" else if (isItemGif) "image" else null,
       isGif = if (isItemGif) true else null,
       durationSec = if (isItemGif && durationSecInt > 0) durationSecInt else null,
       mediaSizeBytes = ...,
       ```
     * پس از دریافت پاسخ موفق از سرور (`ApiResult.Success`), اگر `isItemGif` بود، خودکار گیف ارسال‌شده را با `app.gifRepository.saveGifAndSync(repo, ...)` در «گیف‌های من» ذخیره و با سرور همگام کن!
2. در متد `sendGifMessage(context: Context, gif: GifItem, forceSilent: Boolean? = null)` (خط ۱۳۳۸ — **ارسال مجدد بدون مصرف حجم اینترنت / Zero-Reupload!**):
   - مطمئن شو **هیچ آپلود یا دانلودی انجام نمی‌شود** — فقط یک `SendMessageRequest` سبک با فیلدهای کامل زیر فرستاده می‌شود:
     ```kotlin
     val req =
       SendMessageRequest(
         messageType = "gif_link",
         mediaType = if (gif.isVideo) "video" else "image",
         mediaUrl = cleanUrl,
         mediaFilename = gif.filename?.takeIf { it.isNotBlank() } ?: if (gif.isVideo) "gif.mp4" else "animation.gif",
         mediaSizeBytes = gif.sizeBytes,
         isGif = true,
         durationSec = gif.durationSec?.toInt()?.takeIf { it > 0 },
         replyToId = _uiState.value.replyTo?.id,
         isSilent = isSilent,
         clientMsgId = nextClientMsgId(),
       )
     ```
   - این کار فقط حدود ۲۰۰ بایت JSON به سرور می‌فرستد و **صفر بایت از حجم اینترنت کاربر برای آپلود مصرف می‌کند**!

---

## بخش ۴ — بازسازی تمیز `CardinalGifRepository.kt` و `CardinalEmojiPanel.kt` (ذخیره برای همه + سینک سرور + پشتیبانی کامل ویدیو-گیف)

### ۴.۱ — در `app/src/main/java/com/example/data/media/CardinalGifRepository.kt`
1. **حذف کامل `curatedGifs` خارجی (لینک‌های هاردکدشده Giphy) و `searchOnlineGifs`!** کاربر فقط گیف‌های واقعی خود و گیف‌هایی که از چت‌ها ذخیره کرده می‌خواهد.
2. مدل `GifItem` را با فیلدهای سرور هم‌تراز کن:
   ```kotlin
   @Immutable
   data class GifItem(
     val id: Long = 0L,
     val url: String,
     val filename: String? = null,
     val format: String? = null,
     val mime: String? = null,
     val sizeBytes: Long? = null,
     val durationSec: Double? = null,
     val isVideo: Boolean = true,
     val savedAt: Long = 0L,
   )
   ```
3. ذخیره‌سازی دوگانه (کش محلی `saved_gifs_v2.json` + سینک سرور `/api/v1/gifs`):
   - `suspend fun syncFromServer(repo: CardinalRepository)`: خواندن `repo.listSavedGifs()`، تبدیل به `List<GifItem>`، ذخیره در دیسک و به‌روزرسانی `_savedGifsFlow`.
   - `fun saveGifAndSync(repo: CardinalRepository, item: GifItem, scope: CoroutineScope)`:
     1. فوراً در `_savedGifsFlow` و `saved_gifs_v2.json` ذخیره می‌کند (بدون تأخیر UI!).
     2. در پس‌زمینه (`Dispatchers.IO`) `repo.saveGifToServer(...)` را صدا می‌زند تا در اکانت کاربر (هم اندروید هم وب) ذخیره بماند!
   - `fun removeGifAndSync(repo: CardinalRepository, url: String, scope: CoroutineScope)`: حذف فوری از محلی + فراخوانی `repo.deleteSavedGifFromServer(...)`.
4. **کش دیسکی هوشمند برای پخش ویدیو-گیف‌ها (`GifStreamCache` در همین فایل یا فایل مستقل):**
   - متد `suspend fun resolveCachedGifFile(context: Context, url: String, okHttpClient: OkHttpClient): File?`:
     * مسیر کش: `File(context.cacheDir, "gif_stream_cache/${sha256(url)}.mp4")` (سقف کش دیسکی مثلاً ۶۰ مگابایت با پاک‌سازی LRU فایل‌های قدیمی‌تر).
     * اگر فایل از قبل در کش (یا در `downloadManager`) وجود داشت و `length() > 0` بود → **فوراً همان فایل محلی را برمی‌گرداند (صفر مصرف اینترنت مجدد!)**.
     * در غیر این صورت، یک بار با `okHttpClient` (با همان Headerها و redirectهای استاندارد) دانلود و به صورت اتمی (`.tmp` → `renameTo`) در کش ذخیره کرده و برمی‌گرداند!

### ۴.۲ — در `app/src/main/java/com/example/ui/components/CardinalEmojiPanel.kt`
1. در حالت **`GIF`**:
   - حفظ دکمه واضح **`😊 ایموجی`** برای بازگشت سریع به ایموجی‌ها + دکمه **`GIF`** کنار ردیف ایموجی‌ها در حالت ایموجی!
   - حذف چیپ‌های دسته‌بندی خارجی (`خنده/عشق/تایید/...`) و نمایش مستقیم **«گیف‌های ذخیره‌شده من»** (با کادر جستجوی اختیاری روی نام فایل و دکمه **`+ گیف`** برای انتخاب ویدیو زیر ۲۰ ثانیه یا فایل `.gif` از گوشی!).
   - هنگام باز شدن نمای گیف (`LaunchedEffect(panelMode)`): فراخوانی `app.gifRepository.syncFromServer(app.repository)` تا گیف‌هایی که کاربر در وب ذخیره کرده هم بلافاصله دیده شوند!
   - **نمایش صحیح ویدیو-گیف‌ها در گرید ۳ ستونه پنل گیف:**
     * اگر `gif.isVideo`:
       - اگر `downloadPrefs.autoPlayGifs == true` باشد و فایل کش محلی وجود داشته باشد (یا با `coil-video` `videoFrameMillis(400L)`): پیش‌نمایش فریم اول ویدیو با `AsyncImage(ImageRequest.Builder(context).data(cachedOrUrl).videoFrameMillis(400L).build())` همیشه واضح و سریع نمایش داده شود و روی فایل‌های کش‌شده می‌تواند بدون مصرف حجم اضافه نمایش داده شود!
       - اگر `gif.isVideo == false` (`.gif` کلاسیک): نمایش با `AsyncImage` و `repeatCount(-1)` (وقتی `autoPlayGifs == true` است)!
     * اگر لیست خالی بود: متن راهنمای تمیز فارسی:
       > «هنوز گیفی ذخیره نکرده‌اید.
       > می‌توانید ویدیوهای کمتر از ۲۰ ثانیه را به‌عنوان «گیف» ارسال کنید یا روی گیف‌های داخل چت گزینه «ذخیره در گیف‌های من» را بزنید تا بدون مصرف حجم اینترنت دوباره برای دیگران ارسال شوند.»
   - **دکمه `+ گیف` در پنل گیف (`ChatDetailScreen.kt`):**
     * به جای فقط `arrayOf("image/gif")`, انتخابگر فایل اجازه انتخاب **`arrayOf("video/*", "image/gif")`** را بدهد!
     * وقتی کاربر یک ویدیو انتخاب کرد، با `MediaMetadataRetriever` مدت‌زمانش چک شود:
       - اگر `< 20_000L` میلی‌ثانیه بود → مستقیم با `uploadAndSendMedia(uris = listOf(uri), caption = "", sendAsFile = false, sendAsGif = true, isSilent = state.isSilentSend)` به عنوان گیف ارسال و ذخیره شود!
       - اگر `>= 20_000L` بود → Toast شفاف نمایش داده شود: `"برای ارسال به عنوان گیف، مدت ویدیو باید کمتر از ۲۰ ثانیه باشد."`

---

## بخش ۵ — اصلاح کامل `LinkMediaCard`، `LoopingGifVideoBox` و `MediaLightboxDialog` در `CardinalComponents.kt`

### ۵.۱ — خواندن تنظیمات زنده کاربر در `LinkMediaCard` (`CardinalComponents.kt` خط ۱۴۹۰)
در ابتدای `LinkMediaCard`:
```kotlin
val downloadPrefs by
  app.repository.prefs.downloadPreferencesFlow.collectAsStateWithLifecycle(
    initialValue = DownloadPreferences()
  )
```
و اصلاح کامل مقدار اولیه `isRevealed` (خط ۱۵۱۸) که قبلاً اشتباه بود:
```kotlin
var isRevealed by remember(media.url, isGif, isImage, downloadPrefs.autoPlayGifs, downloadPrefs.autoDownloadImagesWifi) {
  mutableStateOf(
    when {
      downloadedRecord != null -> true
      isGif -> downloadPrefs.autoPlayGifs
      isImage -> downloadPrefs.autoDownloadImagesWifi || downloadPrefs.autoDownloadMobileData
      else -> false
    }
  )
}
```
(و توجه: اگر کاربر در `LinkMediaCard` روی گیفِ متوقف‌شده زمانی که `autoPlayGifs == false` است لمس کرد، فوراً `isRevealed = true` شود و به صورت پشت‌سرهم و بی‌نهایت پخش شود!)

### ۵.۲ — پیش‌نمایش ۱۰۰٪ کامل عکس‌های غیرفایل بدون حتی ۱ پیکسل بریدگی (`Zero-Crop`)
در شاخه `else if (isImage)` (`CardinalComponents.kt` خطوط ۱۶۹۰–۱۷۶۰):
1. **حذف کامل `ContentScale.Crop` و حذف `heightIn(min = 160.dp, max = 280.dp)`!**
2. استفاده از الگوی زیر تا کل عکس (چه عمودی بلند، چه اسکرین‌شات متنی، چه افقی عریض) با نسبت ابعاد واقعی خودش و **کاملاً بدون بریدگی** درون حباب نمایش داده شود بدون اینکه کاربر نیاز به تمام‌صفحه کردن داشته باشد:
```kotlin
val density = LocalDensity.current
val targetWidthPx = remember(density) { with(density) { 276.dp.roundToPx() }.coerceIn(320, 1080) }

Box(
  modifier =
    modifier
      .widthIn(min = 180.dp, max = 276.dp)
      .heightIn(min = 84.dp, max = 440.dp)
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
      .clickable { if (localFile != null || dataBitmap != null || !imgError) showLightbox = true },
  contentAlignment = Alignment.Center,
) {
  if (dataBitmap != null) {
    Image(
      bitmap = dataBitmap,
      contentDescription = media.filename ?: "تصویر",
      contentScale = ContentScale.Fit,
      modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp),
    )
  } else {
    val modelData: Any = localFile ?: safeMediaUrl
    val mediaReq =
      remember(modelData, retryKey, context, targetWidthPx) {
        ImageRequest.Builder(context)
          .data(modelData)
          .size(coil.size.Size(targetWidthPx, coil.size.Dimension.Undefined))
          .scale(coil.size.Scale.FIT)
          .precision(Precision.INEXACT)
          .crossfade(120)
          .setParameter("retry_key", retryKey)
          .build()
      }
    AsyncImage(
      model = mediaReq,
      contentDescription = media.filename ?: "تصویر",
      contentScale = ContentScale.Fit,
      onState = { st ->
        imgLoading = st is AsyncImagePainter.State.Loading
        imgError = st is AsyncImagePainter.State.Error
      },
      modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp),
    )
  }
  // بج‌ها و دکمه تمام‌صفحه گوشه بالا-راست مثل قبل (فقط ظریف‌تر تا روی عکس را نپوشاند)
}
```
> **نکته حیاتی:** با `Size(targetWidthPx, Dimension.Undefined)` + `Scale.FIT` + `ContentScale.Fit` + `heightIn(max = 440.dp)`, Coil تصویر را با عرض کامل حباب و ارتفاع متناسب با نسبت واقعی خود عکس decode می‌کند و `AsyncImage` نیز بدون کوچک‌ترین Crop تمام عکس را از گوشه تا گوشه درون حباب نمایش می‌دهد!

### ۵.۳ — اصلاح `LoopingGifVideoBox` و `MediaLightboxDialog` برای ویدیو-گیف‌ها (`CardinalComponents.kt` خطوط ۲۳۶۸–۲۶۶۰)
1. **در `LoopingGifVideoBox`:**
   - پارامترها: `sourceUrl: String`, `localFile: File? = null`, `modifier: Modifier = Modifier`, `onError: () -> Unit = {}`
   - ابتدا درون `LaunchedEffect(sourceUrl, localFile)` با استفاده از `GifStreamCache.resolveCachedGifFile(...)` فایل محلی کش‌شده را آماده کن (اگر `localFile != null` بود همان استفاده شود؛ در غیر این صورت یک بار در `cacheDir/gif_stream_cache` دانلود و کش شود تا نه خطای redirect/header بخورد و نه در هر بار اسکرول دوباره اینترنت مصرف کند!).
   - تعریف `var videoAspect by remember(sourceUrl) { mutableFloatStateOf(16f / 9f) }`.
   - هنگام آماده‌شدن `MediaPlayer`:
     * `isLooping = true`
     * `setVolume(0f, 0f)`
     * `setOnVideoSizeChangedListener { _, w, h -> if (w > 0 && h > 0) videoAspect = (w.toFloat() / h.toFloat()).coerceIn(0.55f, 2.2f) }`
     * در `Modifier`: اعمال `.aspectRatio(videoAspect)` (در حباب چت) و در `MediaLightboxDialog` حفظ دقیق `aspectRatio` وسط صفحه تا **ویدیو-گیف هرگز کشیده یا بریده نشود!**
   - در حالت `isGif` داخل `LinkMediaCard`:
     * وقتی `!isRevealed` (مثلاً وقتی کاربر در تنظیمات «پخش خودکار گیف‌ها» را خاموش کرده): به جای مستطیل سیاه خالی، برای ویدیو-گیف با `coil-video` (`videoFrameMillis(500L)`) فریم پیش‌نمایش آن همراه با دایره مرکزی **`GIF ▶`** نمایش داده شود و با یک لمس بلافاصله `isRevealed = true` شده و به صورت بی‌نهایت تکرار شود!
     * همچنین یک دکمه جمع‌وجور **«⭐ ذخیره»** (یا آیکون بوکمارک/ستاره در گوشه کارت گیف وقتی باز است + در Lightbox + در منوی تنظیمات پیام در `ChatDetailScreen.kt`) بگذار که برای هر کسی (فرستنده یا گیرنده!) با یک لمس گیف را با `app.gifRepository.saveGifAndSync(app.repository, ...)` ذخیره کند و Toast نمایش دهد: `"در گیف‌های شما ذخیره شد ⭐ (ارسال مجدد بدون مصرف حجم)"`!
2. **در `MediaLightboxDialog` (خط ۲۵۴۱–۲۶۶۰):**
   - افزودن پارامتر `isVideoGif: Boolean = false` و `localFile: File? = null`.
   - وقتی `isGif && isVideoGif` باشد، به جای `AsyncImage` (که روی فایل ویدیویی خطا می‌داد!) مستقیم **`LoopingGifVideoBox`** را تمام‌صفحه با نسبت ابعاد واقعی و تکرار بی‌نهایت نمایش بده، همراه با دکمه بالای صفحه «⭐ ذخیره در گیف‌ها» و «دانلود در گالری»!

---

## چک‌لیست تست و پذیرش نهایی نسخه اندروید (`v3.7.4`)

- [ ] **ویدیو کمتر از ۲۰ ثانیه ← «ارسال به عنوان گیف»:**
  - انتخاب یک ویدیو ۵–۱۹ ثانیه‌ای از گالری (وقتی «ارسال به‌صورت فایل» خاموش است) → نمایش واضح چیپ **`ارسال به عنوان گیف`**.
  - انتخاب یک ویدیو ۲۵+ ثانیه‌ای یا فقط عکس یا فعال‌کردن «ارسال به‌صورت فایل» → مخفی بودن چیپ «ارسال به عنوان گیف».
  - ارسال با تیک «ارسال به عنوان گیف» → ارسال به صورت `gif_link` (`is_gif = true`, `media_type = video`) با پخش بی‌صدا، بج `GIF` و تکرار بی‌نهایت (هم در حباب چت و هم در تمام‌صفحه Lightbox بدون کشیدگی تصویر).
- [ ] **ذخیره گیف توسط بقیه و ارسال مجدد بدون مصرف حجم اینترنت (`Zero-Reupload`):**
  - کاربر دوم (گیرنده) روی گیف دریافتی (در منوی پیام یا Lightbox یا دکمه روی کارت) «ذخیره در گیف‌های من» را می‌زند → گیف هم محلی و هم روی سرور (`/api/v1/gifs`) ذخیره می‌شود و در پنل `GIF` کنار ایموجی‌ها (هم در اندروید و هم در وب) ظاهر می‌شود.
  - ارسال مجدد همان گیف از پنل `GIF` برای چت دیگر → فقط یک درخواست JSON سبک با همان `media_url` ارسال می‌شود و هیچ فایلی دوباره آپلود نمی‌شود (صفر مصرف حجم اینترنت برای ارسال!).
  - حذف کامل گیف‌های هاردکدشده خارجی (`curatedGifs`) از پنل گیف.
- [ ] **تنظیم پخش خودکار گیف‌ها:**
  - در تنظیمات ← دانلود درون‌برنامه‌ای سوییچ **`پخش خودکار گیف‌ها`** موجود است.
  - وقتی روشن است → گیف‌ها خودکار و بی‌وقفه (Loop) در چت پخش می‌شوند.
  - وقتی خاموش است → گیف با فریم پیش‌نمایش و دکمه `GIF ▶` متوقف است و با لمس کاربر باز و بی‌وقفه تکرار می‌شود.
- [ ] **پیش‌نمایش ۱۰۰٪ کامل عکس‌های غیرفایل بدون بریدگی (`Zero-Crop`):**
  - هر عکس غیرفایل (عمودی، افقی، مربعی، اسکرین‌شات متنی) بدون نیاز به دانلود دستی و بدون نیاز به تمام‌صفحه کردن، **به‌طور کامل و بدون بریده‌شدن هیچ لبه‌ای** درون حباب چت نمایش داده می‌شود؛ و عکس‌های ارسالی از تب «فایل» (`sendAsFile = true`) همچنان کارت فایل باقی می‌مانند.
- [ ] **بیلد تمیز:** `./gradlew assembleDebug` بدون خطا و بدون هیچ نشت نام سرویس آپلود شخص ثالث.
