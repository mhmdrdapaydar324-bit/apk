# پرامپت جامع ارتقای نسخه اندروید کاردینال (v3.7.3)
### بازگرداندن ارسال بی‌صدا، پخش بی‌نهایت گیف (Loop)، پیش‌نمایش تلگرامی عکس/ویدیو/گیف، پنل گیف در ایموجی، لمس کنار پیام، کشیدن عمودی برای انتخاب چندتایی و اصلاح عرض حباب ریپلای

> **مخزن هدف:** `https://github.com/mhmdrdapaydar324-bit/apk` (مبتنی بر کامیت فعلی `16c4cbf` — نسخه `3.7.2` / `versionCode = 372`)
> **نسخه خروجی:** `versionCode = 373` / `versionName = "3.7.3"`
> **زبان و فناوری:** ۱۰۰٪ Kotlin + Jetpack Compose + OkHttp + Coil (`coil-compose`, `coil-gif`, `coil-video`) — بدون هیچ وابستگی یا کد پایتون.
> **قانون برندینگ مطلق:** هیچ نام یا دامنه سرویس آپلود شخص ثالثی در هیچ پیام خطا، Toast، لیبل، دیالوگ یا UI نمایش‌داده‌شده به کاربر نباید ظاهر شود.

---

## فهرست دقیق ۷ تغییر الزامی در نسخه `v3.7.3`

1. **بازگرداندن و کامل‌کردن ارسال بی‌صدا (`ارسال بی‌صدا 🔕`)** در همه چت‌ها و کانال‌ها (نگه‌داشتن دکمه ارسال، دکمه زنگوله در کادر پایین کانال، منوی سه‌نقطه بالای چت، نوار وضعیت فعال بالای کادر پیام، و پشتیبانی در ارسال مدیا/ویس/گیف).
2. **تکرار بی‌نهایت و پشت‌سرهم گیف‌ها (Continuous Looping GIF)** به محض باز شدن توسط کاربر (افزودن `coil-gif` و `coil-video` و تنظیم `REPEAT_INFINITE` در حباب چت و Lightbox + `isLooping = true` برای گیف‌های ویدیویی).
3. **پیش‌نمایش تلگرامی درون حباب برای عکس، ویدیو و گیف** وقتی در قالب فایل ارسال نشده‌اند (و حفظ کارت فایل تمیز برای مواردی که کاربر از تب «فایل» در قالب فایل ارسال می‌کند).
4. **افزودن بخش گیف تلگرامی در پنل ایموجی (`CardinalEmojiPanel.kt`)**: دکمه واضح **`GIF`** کنار ردیف ایموجی‌ها برای رفتن به بخش گیف و دکمه **`😊 ایموجی`** در بخش گیف برای بازگشت به ایموجی‌ها، همراه با «گیف‌های ذخیره‌شده من»، افزودن گیف از گوشی، جستجو، دسته‌بندی و ذخیره گیف از داخل چت.
5. **لمس فضای خالی کنار پیام برای باز کردن منوی تنظیمات/عملیات آن پیام** (نه فقط لمس روی خود حباب).
6. **نگه‌داشتن روی پیام و کشیدن انگشت به بالا یا پایین برای انتخاب چندتایی پیام‌ها (Telegram Drag-to-Multi-Select)** با پشتیبانی کامل از `reverseLayout` و Auto-Scroll نرم در لبه‌ها و بدون تداخل با Swipe-to-Reply.
7. **اصلاح کشیده‌شدن بیش‌ازحد عرض حباب پیام‌های ریپلای** (هم برای پیام‌های دریافتی و هم ارسالی) تا عرض حباب دقیقاً هم‌اندازه محتوای پیام و ریپلای باشد.

---

## بخش ۰ — ارتقای Gradle و Coil (`gradle/libs.versions.toml`، `app/build.gradle.kts`، `CardinalApplication.kt`)

### ۰.۱ — افزودن `coil-gif` و `coil-video`
در فایل `gradle/libs.versions.toml`:
- زیر `[libraries]` (در کنار `coil-compose` که با `coilCompose = "2.7.0"` تعریف شده)، این دو کتابخانه را اضافه کن:
```toml
coil-gif = { group = "io.coil-kt", name = "coil-gif", version.ref = "coilCompose" }
coil-video = { group = "io.coil-kt", name = "coil-video", version.ref = "coilCompose" }
```

در فایل `app/build.gradle.kts`:
- `versionCode = 373` و `versionName = "3.7.3"`
- در بلوک `dependencies`:
```kotlin
implementation(libs.coil.gif)
implementation(libs.coil.video)
```

### ۰.۲ — ثبت Decoderهای GIF و Video در `CardinalApplication.kt`
در `app/src/main/java/com/example/CardinalApplication.kt` داخل `override fun newImageLoader(): ImageLoader`:
- این importها را اضافه کن:
```kotlin
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.VideoFrameDecoder
```
- در `ImageLoader.Builder(this)` بلوک `.components { ... }` را اضافه کن:
```kotlin
      .components {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          add(ImageDecoderDecoder.Factory())
        } else {
          add(GifDecoder.Factory())
        }
        add(VideoFrameDecoder.Factory())
      }
```
- همچنین یک نمونه singleton از `CardinalGifRepository` (که در بخش ۴ تعریف می‌شود) در `CardinalApplication` بساز:
```kotlin
lateinit var gifRepository: CardinalGifRepository
  private set
```
و داخل `onCreate()` مقداردهی کن:
```kotlin
gifRepository = CardinalGifRepository(this)
```

---

## بخش ۱ — مدل داده و API (`ApiModels.kt` و `CardinalRepository.kt`)

در `app/src/main/java/com/example/data/model/ApiModels.kt`:

1. در `MediaDto` (حدود خط ۳۲۴) فیلد `isGif` و پراپرتی کمکی `isGifMedia` را اضافه کن:
```kotlin
@JsonClass(generateAdapter = true)
data class MediaDto(
  val url: String,
  val type: String = "file",
  val format: String? = null,
  val mime: String? = null,
  @Json(name = "size_bytes") val sizeBytes: Long? = null,
  val filename: String? = null,
  @Json(name = "blur_by_default") val blurByDefault: Boolean = true,
  @Json(name = "auto_download") val autoDownload: Boolean = false,
  @Json(name = "is_voice") val isVoice: Boolean = false,
  @Json(name = "is_gif") val isGif: Boolean = false,
  @Json(name = "duration_sec") val durationSec: Int? = null,
  val waveform: List<Int>? = null,
) {
  val isGifMedia: Boolean
    get() {
      if (type == "file" || isVoice) return false
      if (isGif) return true
      val ext =
        format?.lowercase()?.trim()
          ?: filename?.substringAfterLast('.', "")?.lowercase()?.trim()
          ?: url.substringBefore('?').substringAfterLast('.', "").lowercase().trim()
      return ext == "gif" || mime?.lowercase()?.trim() == "image/gif"
    }
```

2. در `SendMessageRequest` (حدود خط ۱۰۲۶) فیلد اختیاری `isGif` را اضافه کن:
```kotlin
  @Json(name = "is_gif") val isGif: Boolean? = null,
```

3. در `CardinalRepository.kt` (در متد `sendMessage` یا متدهای wrapper ارسال مدیا): پارامتر `isGif: Boolean? = null` و `isSilent: Boolean = false` را به `SendMessageRequest` پاس بده تا برای ارسال متن، عکس، ویدیو، فایل، ویس و گیف کاملاً پشتیبانی شوند.

---

## بخش ۲ — بازگرداندن و کامل‌کردن ارسال بی‌صدا (`ارسال بی‌صدا 🔕`)

### علت مشکل در نسخه فعلی (`16c4cbf`):
- پس از جایگزینی شیت قدیمی پیوست با `TelegramStyleAttachSheet`، هیچ دکمه یا نشانگر قابل‌رؤیتی برای «ارسال بی‌صدا» باقی نمانده است و تنها مسیر مخفی، نگه‌داشتن ۲ ثانیه‌ای روی دکمه ارسال (آن هم فقط وقتی متن تایپ شده باشد) است که حتی گزینه «ارسال همین پیام بدون صدا» ندارد!

### تغییرات الزامی در `ChatViewModel.kt` و `ChatDetailScreen.kt` و `TelegramAttachSheet.kt`:

1. **در `ChatViewModel.kt` (`sendTextOrEdit` خط ۹۷۹ و متدهای آپلود مدیا/ویس/گیف):**
   - پارامتر اختیاری `forceSilent: Boolean? = null` به `sendTextOrEdit` اضافه کن:
     ```kotlin
     fun sendTextOrEdit(
       rawBodyOverride: String? = null,
       scheduledAtIso: String? = null,
       forceSilent: Boolean? = null,
     )
     ```
   - هنگام ساخت `SendMessageRequest`، مقدار `isSilent = forceSilent ?: state.isSilentSend` قرار بده!
   - هنگام ارسال مدیا (`enqueueOptimisticUploads` / `uploadAndSendMedia`), ارسال ویس (`sendVoiceRecording`), ارسال لینک (`sendMediaLink`) و ارسال گیف (`sendGifMessage`): مقدار `isSilent = forceSilent ?: _uiState.value.isSilentSend` را در `SendMessageRequest` لحاظ کن!

2. **در `ChatDetailScreen.kt` — ۴ نقطه دسترسی واضح و استاندارد تلگرام به «ارسال بی‌صدا»:**
   - **الف) نگه‌داشتن کوتاه روی دکمه ارسال (`chat_send_button` حدود خط ۵۳۴۵–۵۴۷۵):**
     * زمان نگه‌داشتن برای باز شدن منوی گزینه‌های ارسال را روی **۴۵۰ms** (نه ۲ ثانیه!) تنظیم کن و `contentDescription` را به `"ارسال (نگه‌داشتن برای ارسال بی‌صدا و زمان‌بندی)"` تغییر بده.
     * در `DropdownMenu(expanded = showSendOptionsMenu, ...)` (خط ۵۴۴۵) دقیقاً این ۳ گزینه واضح و کارا را بگذار:
       1. **`ارسال بدون صدا 🔕` (ارسال فوری همین پیام)**: بلافاصله منو را ببند، متن `textFieldState` را پاک کن و `onSendSilentOnce(textToSend)` (یعنی `sendTextOrEdit(text, forceSilent = true)`) را صدا بزن — بدون اینکه حالت دائمی بی‌صدا تغییر کند! (دقیقاً مثل تلگرام!)
       2. **`ارسال زمان‌بندی‌شده ⏰`**: باز کردن دیالوگ انتخاب زمان.
       3. **`حالت ارسال بی‌صدا (مداوم)`**: با آیکون تیک/وضعیت `فعال / غیرفعال` که `onToggleSilentSend()` را صدا می‌زند.
   - **ب) دکمه زنگوله اختصاصی در کادر پایین کانال‌ها (مثل تلگرام!):**
     * هرگاه `chatType == "channel"` و کاربر اجازه ارسال دارد (`canSendMessage`), داخل کادر کپسولی پایین (درست کنار آیکون سنجاق) یک `IconButton` جمع‌وجور (`36.dp`) با آیکون `if (isSilentSend) Icons.Outlined.NotificationsOff else Icons.Outlined.NotificationsActive` قرار بده تا ادمین کانال با یک لمس حالت ارسال بی‌صدا/باصدا را عوض کند و یک Toast کوتاه نمایش دهد (`"پیام‌های کانال بدون صدا ارسال می‌شوند 🔕"` / `"پیام‌های کانال با صدا ارسال می‌شوند 🔔"`).
   - **ج) گزینه واضح داخل منوی سه‌نقطه بالای صفحه چت (`chat_more_button`):**
     * برای همه چت‌هایی که `canSendMessage && !isSupportBot` است، آیتم منوی `if (state.isSilentSend) "خاموش کردن ارسال بی‌صدا 🔔" else "ارسال بی‌صدا 🔕"` با آیکون `NotificationsOff` / `NotificationsActive` اضافه کن.
   - **د) نوار وضعیت فعال بالای کادر پیام (Silent Mode Banner):**
     * هر زمان `state.isSilentSend == true` باشد، یک نوار باریک شیک (مشابه نوار Reply/Edit با رنگ لطیف `extColors.accentSoft` و ارتفاع ~۳۲dp) بالای کادر تایپ نمایش بده:
       * آیکون `Icons.Outlined.NotificationsOff` + متن `"حالت ارسال بی‌صدا فعال است — پیام‌ها بدون اعلان ارسال می‌شوند"` + دکمه کوچک `✕` (`onToggleSilentSend`) برای غیرفعال‌کردن آنی!
   - **هـ) سوییچ بی‌صدا هنگام ارسال عکس/ویدیو/فایل در `TelegramStyleAttachSheet`:**
     * در نوار پایینی/کپشن شیت پیوست (وقتی فایل یا عکس/ویدیو انتخاب شده)، یک آیکون زنگوله کوچک `🔕` قرار بده تا کاربر بتواند مدیا را هم به صورت بی‌صدا بفرستد (`sendSilent: Boolean`).

---

## بخش ۳ — تکرار بی‌نهایت گیف (Loop) و پیش‌نمایش تلگرامی عکس، ویدیو و گیف (`CardinalComponents.kt` و `TelegramAttachSheet.kt`)

### ۳.۱ — تفکیک واقعی «ارسال به عنوان عکس/ویدیو/گیف» در برابر «ارسال در قالب فایل»
1. در `app/src/main/java/com/example/ui/components/TelegramAttachSheet.kt` (خط ۹۰):
   - امضای callback آپلود را به شکل زیر به‌روزرسانی کن:
     ```kotlin
     onEnqueueUploads: (uris: List<Uri>, caption: String, sendAsFile: Boolean, isSilent: Boolean) -> Unit
     ```
   - وقتی کاربر از **تب گالری (`AttachTab.GALLERY`)** یا **دوربین** ارسال می‌کند:
     * پیش‌فرض `sendAsFile = false` بفرست (تا عکس، ویدیو و گیف دقیقاً با `image_link` / `video_link` / `gif_link` ارسال شده و **پیش‌نمایش کامل تلگرامی** داشته باشند!).
     * روی دکمه ارسال گالری (با نگه‌داشتن یا آیکون کوچک کنار ارسال) گزینه اختیاری «ارسال در قالب فایل (بدون فشرده‌سازی)» با `sendAsFile = true` نیز در دسترس باشد.
   - وقتی کاربر از **تب فایل (`AttachTab.FILE`)** فایل انتخاب و ارسال می‌کند:
     * همیشه **`sendAsFile = true`** پاس بده!
2. در `ChatViewModel.kt` (متد `enqueueOptimisticUploads`):
   - پارامترهای `sendAsFile: Boolean = false` و `isSilent: Boolean = _uiState.value.isSilentSend` را اضافه کن.
   - اگر `sendAsFile == true`:
     * در پیام Optimistic (`PendingUploadState`) نوع را `file` (کارت فایل با حلقه پیشرفت، بدون پیش‌نمایش تمام‌عرض عکس/ویدیو) قرار بده.
     * پس از آپلود، در `SendMessageRequest` حتماً `messageType = "file_link"` و `isGif = false` بفرست!
   - اگر `sendAsFile == false`:
     * اگر MIME برابر `image/gif` یا پسوند `.gif` بود → `messageType = "gif_link"` و `isGif = true`!
     * اگر عکس بود → `messageType = "image_link"`!
     * اگر ویدیو بود → `messageType = "video_link"`!
     * پس از ارسال موفق یک گیف (`isGif == true`)، به صورت خودکار آن را در `app.gifRepository.saveGif(...)` ذخیره کن تا در «گیف‌های من» بماند!

### ۳.۲ — بازطراحی `LinkMediaCard` و Lightbox در `CardinalComponents.kt` (خطوط ۱۴۵۲–۱۹۰۰)
این بخش باید **دقیقاً حس و رفتار تلگرام** را ارائه دهد:

1. **فقط فایل‌ها (`media.type == "file"` و `!media.isVoice`):**
   - همان کارت فایل شیک و جمع‌وجور (`Surface` با آیکون فایل، نام، حجم، دایره پیشرفت دانلود و باز کردن پس از دانلود) بماند و پیش‌نمایش تمام‌عرض تصویری نداشته باشد.

2. **تنظیم پیش‌فرض دانلود خودکار برای پیش‌نمایش رسانه (`SessionPreferences` / `LinkMediaCard`):**
   - برای **عکس، ویدیو و گیف** که در قالب فایل ارسال نشده‌اند (`media.type != "file"`):
     * هرگز کارت متنی شبیه فایل (`Surface` مستطیلی با متن «تصویر • برای نمایش لمس کنید») نمایش نده!
     * همیشه درون یک **کادر رسانه‌ای تلگرامی (`Box` با `RoundedCornerShape(14.dp)` و `widthIn(min = 210.dp, max = 276.dp)`)** نمایش بده!

3. **عکس (`media.type == "image"` و `!media.isGifMedia`):**
   - ارتفاع کادر: `heightIn(min = 160.dp, max = 290.dp)`.
   - اگر فایل قبلاً دانلود شده (`downloadedRecord != null`) یا دانلود خودکار عکس برای این چت روشن است یا کاربر این پیام را خودش باز کرده (`isRevealed`):
     * نمایش شفاف و کامل عکس با `AsyncImage` (`ContentScale.Crop`)؛ لمس روی عکس → باز کردن `MediaLightboxDialog` تمام‌صفحه با زوم، دکمه ذخیره در گالری و اشتراک‌گذاری.
   - اگر هنوز باز/دانلود نشده (`!isRevealed` و دانلود خودکار خاموش است):
     * نمایش **کادر تصویری پیش‌نمایش** (پس‌زمینه گرادیانی تیره لطیف با آیکون/الگوی محو) + گوشه بالا-چپ بج کوچک شیشه‌ای مثلاً `JPG • 1.2 MB` + در مرکز کادر، دایره شیشه‌ای `52.dp` با آیکون دانلود (`Icons.Rounded.ArrowDownward`) یا هنگام دانلود **حلقه پیشرفت دایره‌ای (`CircularProgressIndicator`) + `✕` برای لغو**!
     * به محض اتمام دانلود (یا یک لمس کاربر)، بلافاصله `isRevealed = true` شده و عکس شفاف درون حباب ظاهر می‌شود!

4. **گیف (`media.isGifMedia == true`) — با پخش تکرارشونده بی‌نهایت (Loop)!**
   - کادر رسانه‌ای تلگرامی (`widthIn(min = 200.dp, max = 268.dp)`, `heightIn(min = 150.dp, max = 260.dp)`, `RoundedCornerShape(14.dp)`).
   - **بج همیشگی `GIF`** در گوشه بالا-چپ کادر (`Surface(color = Color.Black.copy(alpha = 0.62f), shape = RoundedCornerShape(8.dp))` با متن سفید Bold `"GIF"` + در صورت موجود بودن حجم فایل).
   - **قبل از باز شدن توسط کاربر** (اگر نه دانلود شده و نه دانلود خودکار روشن است و نه کاربر لمس کرده):
     * نمایش کادر پیش‌نمایش گیف با دایره مرکزی `54.dp` حاوی آیکون دانلود و لیبل `"GIF"` (و حین دانلود، حلقه پیشرفت دایره‌ای + `✕`).
   - **به محض باز شدن توسط کاربر (`isRevealed` یا `downloadedRecord != null`) — تکرار بی‌نهایت (Continuous Loop):**
     * **برای گیف تصویری (`.gif` / `media.type == "image"`):**
       استفاده از `AsyncImage` با `ImageRequest.Builder(context)`:
       ```kotlin
       import coil.decode.ImageDecoderDecoder
       import coil.request.repeatCount

       val gifRequest = remember(effectiveModel, retryKey) {
         ImageRequest.Builder(context)
           .data(effectiveModel) // اولویت با downloadedRecord?.localFile وگرنه safeMediaUrl
           .repeatCount(ImageDecoderDecoder.REPEAT_INFINITE) // = -1 : تکرار بی‌نهایت پشت سر هم!
           .allowHardware(false) // جلوگیری از قفل شدن روی فریم اول در برخی GPUها
           .crossfade(false)
           .build()
       }
       ```
       این تنظیم تضمین می‌کند گیف هم داخل حباب چت و هم داخل Lightbox تمام‌صفحه، **پشت سر هم و بدون توقف تکرار (Loop)** شود!
     * **برای گیف ویدیویی (`media.type == "video" && media.isGifMedia`):**
       ساخت کامپوننت سبک `LoopingGifVideoBox(source: Any, modifier: Modifier)` با `AndroidView` + `TextureView` + `android.media.MediaPlayer`:
       - تنظیم `mediaPlayer.isLooping = true` و `mediaPlayer.setVolume(0f, 0f)` (بی‌صدا مثل تلگرام!)
       - پشتیبانی از هر دو منبع `File` محلی (از `downloadedRecord`) و `Uri`/URL شبکه
       - آزادسازی تمیز `mediaPlayer.release()` داخل `DisposableEffect.onDispose` و توقف/شروع هوشمند با `LifecycleEventObserver` (روی `ON_PAUSE` مکث و روی `ON_RESUME` ادامه پخش) تا مصرف باتری و حافظه بهینه بماند!
   - **دکمه‌های روی Lightbox گیف (و منوی پیام گیف):**
     * هنگام لمس گیفِ بازشده → باز شدن Lightbox تمام‌صفحه با ادامه Loop بی‌نهایت + دکمه **«⭐ ذخیره در گیف‌های من»** (که در `CardinalGifRepository` ذخیره می‌کند و Toast `"در گیف‌های شما ذخیره شد"` می‌دهد) + دکمه ذخیره در گالری!

5. **ویدیو (`media.type == "video"` و `!media.isGifMedia`) — پیش‌نمایش تلگرامی + پلیر درون‌برنامه‌ای:**
   - کادر ویدیویی تلگرامی (`widthIn(min = 220.dp, max = 276.dp)`, `height(206.dp)`, `RoundedCornerShape(14.dp)`).
   - **نمایش فریم پیش‌نمایش ویدیو (Thumbnail):**
     * استفاده از `coil-video` (`VideoFrameDecoder`) روی `ImageRequest`:
       ```kotlin
       import coil.request.videoFrameMillis

       val videoThumbReq = remember(thumbSource) {
         ImageRequest.Builder(context)
           .data(thumbSource) // اگر downloadedRecord != null فایل محلی؛ وگرنه اگر پیش‌نمایش شبکه فعال است safeMediaUrl
           .videoFrameMillis(800L)
           .crossfade(true)
           .build()
       }
       ```
     * اگر منبع ویدیو هنوز دانلود نشده و استخراج فریم ریموت در آن لحظه میسر نبود، یک پس‌زمینه گرادیانی سینمایی تیره با آیکون محو فیلم به عنوان fallback نمایش داده شود (تا هیچ‌وقت کادر خالی یا آیکون خطا نباشد!).
   - **گوشه بالا-چپ:** بج شیشه‌ای تیره با آیکون `Icons.Rounded.Videocam` + مدت‌زمان یا حجم فایل (مثلاً `4.8 MB • MP4`).
   - **مرکز کادر:** دایره شیشه‌ای `56.dp`:
     * اگر در حال دانلود است (`isDownloading`): حلقه پیشرفت دایره‌ای (`CircularProgressIndicator`) + درصد پیشرفت + `✕` برای لغو!
     * اگر دانلود شده (`downloadedRecord != null`): آیکون واضح `Icons.Rounded.PlayArrow` (`32.dp`, سفید) — با یک لمس، **پخش‌کننده ویدیوی درون‌برنامه‌ای (`CardinalVideoPlayerDialog`)** باز می‌شود!
     * اگر هنوز دانلود نشده: آیکون دانلود (`Icons.Rounded.ArrowDownward`) یا `▶` با زیرنویس حجم فایل — با یک لمس، دانلود درون‌برنامه‌ای با دایره پیشرفت شروع شده و بلافاصله پس از تکمیل، ویدیو در پلیر درون‌برنامه‌ای پخش می‌شود!
   - **پخش‌کننده ویدیوی درون‌برنامه‌ای (`CardinalVideoPlayerDialog`):**
     * یک `Dialog(properties = DialogProperties(usePlatformDefaultWidth = false))` تمام‌صفحه با پس‌زمینه مشکی، `AndroidView` حاوی `VideoView` + `MediaController` (امکان Play/Pause/Seek)، نوار بالا با دکمه بستن، دکمه «ذخیره در گالری» و دکمه «باز کردن با پلیر گوشی»!

---

## بخش ۴ — پنل گیف تلگرامی در کنار ایموجی‌ها (`CardinalEmojiPanel.kt` + `CardinalGifRepository.kt`)

### ۴.۱ — ساخت `app/src/main/java/com/example/data/media/CardinalGifRepository.kt`
یک ریپازیتوری تمیز و کاملاً بومی (Kotlin + OkHttp + Moshi/org.json) با ویژگی‌های زیر:
1. **مدل داده:**
   ```kotlin
   data class GifItem(
     val url: String,
     val previewUrl: String = url,
     val title: String = "گیف",
     val category: String = "popular", // saved, popular, laugh, love, ok, react, cute
     val isVideo: Boolean = false,
     val isSaved: Boolean = false,
   )
   ```
2. **ذخیره‌سازی دائمی «گیف‌های من» (`saved_gifs_v1.json` در `context.filesDir`):**
   - `val savedGifsFlow: StateFlow<List<GifItem>>`
   - متد `saveGif(item: GifItem)`: اضافه کردن به ابتدای لیست (بدون تکرار بر اساس `url`، حداکثر ۱۰۰ گیف) و نوشتن اتمی روی دیسک.
   - متد `removeSavedGif(url: String)`: حذف از لیست و به‌روزرسانی فوری `savedGifsFlow`.
   - متد `isGifSaved(url: String): Boolean`.
3. **پک گیف‌های آماده محبوب + پشتیبانی از جستجو (با fallback بی‌قطعی):**
   - لیست آماده و دسته‌بندی‌شده (`laugh`، `love`، `ok`، `react`، `cute`) از گیف‌های پرکاربرد (با تگ‌های فارسی و انگلیسی برای جستجوی سریع و فوری مثل «خنده»، «قلب»، «سلام»، «لایک»، «گربه»، «عالی»، «تعجب»، «ممنون»، «تشویق»، ...) تا حتی **در اولین باز کردن اپ و یا در اینترنت محدود** پنل گیف همیشه پر، زنده و فوری کار کند!
   - همچنین متد `suspend fun searchOnlineGifs(query: String): List<GifItem>` که در صورت در دسترس بودن، جستجوی آنلاین را با timeout کوتاه (۳.۵ ثانیه) اجرا کرده و نتایج را با گیف‌های ذخیره‌شده و داخلی ترکیب کند (در صورت خطا/فیلتر، بی‌سروصدا و بدون Toast خطا روی نتایج داخلی + ذخیره‌شده بماند!).

### ۴.۲ — ارتقای `app/src/main/java/com/example/ui/components/CardinalEmojiPanel.kt`
دقیقاً مطابق طراحی تلگرام و توضیح صریح کاربر:
- افزودن `enum class EmojiPanelMode { EMOJI, GIF }` و یک state برای آن (`var panelMode by rememberSaveable { mutableStateOf(EmojiPanelMode.EMOJI) }`).
- **اضافه کردن callbackهای جدید به `CardinalEmojiPanel`:**
  ```kotlin
  @Composable
  fun CardinalEmojiPanel(
    onEmojiSelected: (String) -> Unit,
    onBackspace: () -> Unit,
    onGifSelected: (GifItem) -> Unit,
    onPickLocalGif: () -> Unit,
    modifier: Modifier = Modifier,
  )
  ```
- **حالت `EMOJI` (ایموجی):**
  * در **نوار بالای پنل (دقیقاً کنار ردیف دسته‌های ایموجی‌ها!)**:
    - همان دسته‌های ایموجی در یک `Row(modifier = Modifier.weight(1f).horizontalScroll(...))`
    - **دقیقاً کنار ردیف ایموجی‌ها** یک دکمه برجسته و شیک **`GIF`** (`Surface` با گوشه‌های گرد `10.dp`, کادر `1.dp` به رنگ `extColors.accent`, پس‌زمینه `extColors.accentSoft` و متن Bold `"GIF"`) که با لمس آن بلافاصله `panelMode = EmojiPanelMode.GIF` می‌شود!
    - و آیکون `Backspace` کنار آن.
  * گرید ایموجی‌ها (`LazyVerticalGrid`) دقیقاً مثل قبل حفظ شود.
- **حالت `GIF` (گیف):**
  * **نوار بالای پنل (هم‌تراز با نوار ایموجی):**
    - دکمه واضح **`😊 ایموجی`** (`Surface` با گوشه‌های گرد `10.dp` و آیکون `Icons.Outlined.Mood` + متن `"ایموجی"`) که با یک لمس بلافاصله `panelMode = EmojiPanelMode.EMOJI` را برمی‌گرداند!
    - کادر جستجوی جمع‌وجور (`جستجوی گیف...`) با `BasicTextField` تمیز.
    - دکمه **`+ گیف`** (`Icons.Rounded.AddPhotoAlternate` یا `FilledTonalIconButton`) برای انتخاب فایل `.gif` از گالری گوشی (`onPickLocalGif()`) تا کاربر هر گیفی از گوشی خود دارد را مستقیم آپلود، ارسال و در «گیف‌های من» ذخیره کند!
  * **نوار چیپ‌های دسته‌بندی افقی (`LazyRow`)**:
    - `همه` | `⭐ ذخیره‌شده` | `😂 خنده` | `❤️ عشق` | `👍 تایید` | `😮 واکنش` | `🐱 بامزه`
  * **گرید ۳ ستونه گیف‌ها (`LazyVerticalGrid(columns = GridCells.Fixed(3), ...)`):**
    - هر خانه با `aspectRatio(1f)` و `RoundedCornerShape(10.dp)` و `AsyncImage` با `repeatCount(ImageDecoderDecoder.REPEAT_INFINITE)` و `allowHardware(false)` تا گیف‌ها زنده و روان در پنل نمایش داده شوند!
    - بج کوچک `GIF` گوشه بالا-چپ هر خانه.
    - **یک لمس روی گیف:** فراخوانی `onGifSelected(gif)` → ارسال فوری به چت فعلی با `message_type = "gif_link", is_gif = true`، ذخیره خودکار در «گیف‌های من» و بستن (یا باز ماندنِ اختیاری) پنل.
    - **نگه‌داشتن (Long-Press) روی گیف ذخیره‌شده:** نمایش منوی کوچک «حذف از گیف‌های من» (با آیکون سطل زباله) برای مدیریت راحت گیف‌ها!
- **نوار سوییچ پایینی (Bottom Switch Pill — اختیاری و تکمیلی مثل تلگرام):**
  * یک نوار ظریف `38.dp` در پایین پنل با دو تب مرکزی `[ 😊 ایموجی  |  GIF ]` برای تغییر تک‌دستی فوق‌العاده راحت بین ایموجی و گیف!
- **اتصال در `ChatDetailScreen.kt`:**
  * تعریف یک `ActivityResultContracts.OpenDocument()` (یا `GetContent`) اختصاصی برای انتخاب گیف (`arrayOf("image/gif")`) در `ChatDetailScreen.kt` که پس از انتخاب فایل، آن را با `viewModel.enqueueOptimisticUploads(listOf(uri), caption = "", sendAsFile = false, isSilent = state.isSilentSend)` آپلود و ارسال می‌کند (چون پسوند/MIME آن `gif` است، خودکار `isGif = true` ارسال و در `gifRepository` ذخیره می‌شود!).
  * تعریف متد `viewModel.sendGifMessage(gif: GifItem)` در `ChatViewModel.kt` که با `messageType = "gif_link"`, `mediaUrl = gif.url`, `isGif = true`, `isSilent = state.isSilentSend`, `replyToId = state.replyTo?.id` پیام را می‌فرستد و `app.gifRepository.saveGif(gif)` را صدا می‌زند!
  * همچنین در منوی اکشن پیام (وقتی `message.media?.isGifMedia == true` باشد)، گزینه **«ذخیره در گیف‌های من ⭐»** را اضافه کن!

---

## بخش ۵ — لمس فضای خالی کنار پیام برای باز کردن منوی تنظیمات پیام (`ChatDetailScreen.kt`)

### علت مشکل در نسخه فعلی (`16c4cbf`):
- در `ChatDetailScreen.kt` خطوط `4050–4062`، `Box` بیرونی کل سطر پیام (`Modifier.fillMaxWidth()`) فقط در حالت `isSelectionMode && isSelectable` کلیک‌پذیر است! در حالت عادی، `combinedClickable` فقط روی `Box` حباب پیام است و لمس فضای خالی چپ یا راست کنار پیام هیچ واکنشی ندارد.

### اصلاح دقیق در `ChatDetailScreen.kt` (خطوط `4048–4068`):
روی `Box` بیرونی کل سطر پیام (`Modifier.fillMaxWidth()`):
```kotlin
  val canOpenRowMenu = !message.isDeleted && message.id > 0L && message.messageType != "system"
  val rowInteractionSource = remember { MutableInteractionSource() }
  Box(
    modifier =
      Modifier.fillMaxWidth()
        .background(rowBg)
        .then(
          if (canOpenRowMenu || (isSelectionMode && isSelectable)) {
            Modifier.combinedClickable(
              interactionSource = rowInteractionSource,
              indication = null, // بدون افکت موج زشت روی کل عرض سطر — پاسخ آنی مثل تلگرام
              onClick = {
                if (isSelectionMode && isSelectable) {
                  onToggleSelect()
                } else if (canOpenRowMenu) {
                  onMenuClick()
                }
              },
              onLongClick = {
                if (isSelectable) {
                  if (isSelectionMode) onToggleSelect() else onEnterSelection()
                }
              },
            )
          } else Modifier
        )
        .padding(
          start = 8.dp,
          end = 8.dp,
          top = topPad,
          bottom = bottomPad,
        )
  )
```
**نتیجه:**
- چه کاربر روی حباب پیام بزند و چه روی **فضای خالی کنار پیام** (سمت چپ پیام‌های ارسالی یا سمت راست پیام‌های دریافتی)، بلافاصله منوی تنظیمات و عملیات همان پیام (پاسخ، ویرایش، فوروارد، کپی، سنجاق، حذف، واکنش‌ها، ذخیره گیف و...) باز می‌شود!
- تمام عناصر تعاملی داخل سطر (آواتار فرستنده، لینک‌ها، ریپلای، دکمه‌های مدیا، واکنش‌ها) کلیک خودشان را مصرف می‌کنند و کاملاً مستقل کار می‌کنند.

---

## بخش ۶ — نگه‌داشتن روی پیام + کشیدن به بالا یا پایین برای انتخاب چندتایی (`ChatDetailScreen.kt` و `ChatViewModel.kt`)

### نیازمندی دقیق کاربر:
> «میخوام وقتی کاربر روی یک پیام نگهمیداره و به سمت بالا یا پایین میکشه بتونه بقیه پیام هارو هم با اون پیام انتخاب بکنه»

### طراحی مهندسی دقیق بدون تداخل با `reverseLayout` و `Swipe-to-Reply`:

1. **متد اتمی انتخاب بازه‌ای در `ChatViewModel.kt`:**
   ```kotlin
   fun applyDragSelection(
     baseSelectedIds: Set<Long>,
     rangeSelectableIds: Set<Long>,
     selectRange: Boolean,
   ) {
     _uiState.update { st ->
       val next =
         if (selectRange) baseSelectedIds + rangeSelectableIds
         else baseSelectedIds - rangeSelectableIds
       st.copy(
         isSelectionMode = next.isNotEmpty() || st.isSelectionMode,
         selectedMessageIds = next,
       )
     }
   }
   ```
   (دقت کن در `ChatDetailScreen.kt` اگر `state.selectedMessageIds` هنگام خروج از درگ خالی بود، به صورت خودکار `exitSelectionMode()` صدا زده شود.)

2. **تبدیل دقیق مختصات `y` انگشت به `messageId` با احترام به `reverseLayout = isReversed` (`ChatDetailScreen.kt` حدود خط ۲۱۱۶):**
   در کد فعلی `ChatDetailScreen.kt:2118`، لیست پیام‌ها با `reverseLayout = isReversed` رندر می‌شود. بنابراین تابع Hit-Test حتماً باید دقیقاً همین فرمول را رعایت کند:
   ```kotlin
   fun findMessageIdAtY(yPx: Float, containerHeightPx: Int): Long {
     val layoutInfo = listState.layoutInfo
     val mainAxisPos =
       if (isReversed) (containerHeightPx - yPx) + layoutInfo.viewportStartOffset
       else yPx + layoutInfo.viewportStartOffset
     val visible = layoutInfo.visibleItemsInfo
     for (i in visible.indices) {
       val info = visible[i]
       if (mainAxisPos >= info.offset && mainAxisPos <= info.offset + info.size) {
         return info.key as? Long ?: -1L
       }
     }
     return -1L
   }
   ```

3. **پیاده‌سازی ژست Long-Press + Vertical Drag Multi-Select با Auto-Scroll در `ChatDetailScreen.kt`:**
   - تعریف stateهای سبک برای Auto-Scroll در لبه‌های بالا و پایین:
     ```kotlin
     var dragAutoScrollVelocity by remember(effectiveChatId) { mutableFloatStateOf(0f) }
     var activeDragPointerY by remember(effectiveChatId) { mutableFloatStateOf(-1f) }
     var dragAnchorIndex by remember(effectiveChatId) { mutableIntStateOf(-1) }
     var dragBaseSelection by remember(effectiveChatId) { mutableStateOf<Set<Long>>(emptySet()) }
     var dragSelectMode by remember(effectiveChatId) { mutableStateOf(true) }
     var dragLastVisitedMsgId by remember(effectiveChatId) { mutableLongStateOf(-1L) }
     var lazyListHeightPx by remember { mutableIntStateOf(0) }
     ```
   - یک helper سبک `updateDragRangeForY(yPx: Float)`:
     * `hitId = findMessageIdAtY(yPx, lazyListHeightPx)`
     * پیدا کردن `currentIdx` در `latestDisplayedMessages` (که آرایه فعلی پیام‌های نمایشی است)
     * اگر `dragAnchorIndex >= 0 && currentIdx >= 0`:
       - محاسبه بازه `val lo = minOf(dragAnchorIndex, currentIdx)` و `val hi = maxOf(dragAnchorIndex, currentIdx)`
       - جمع‌آوری تمام `msg.id`های قابل انتخاب در بازه `lo..hi` (`msg.id > 0L && !msg.isDeleted && msg.messageType != "deleted" && msg.messageType != "system"`)
       - فراخوانی `viewModel.applyDragSelection(dragBaseSelection, rangeIds, dragSelectMode)`
       - اگر `hitId != dragLastVisitedMsgId`:
         * `dragLastVisitedMsgId = hitId`
         * `haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)` (ویبره فوق‌العاده لطیف روی هر پیام جدید!)
   - **Auto-Scroll نرم در لبه‌های بالا و پایین صفحه:**
     ```kotlin
     LaunchedEffect(dragAutoScrollVelocity) {
       if (dragAutoScrollVelocity == 0f) return@LaunchedEffect
       while (isActive && dragAutoScrollVelocity != 0f) {
         // در reverseLayout جهت scrollBy برعکس است
         val signedDelta = if (isReversed) -dragAutoScrollVelocity else dragAutoScrollVelocity
         listState.scrollBy(signedDelta)
         if (activeDragPointerY >= 0f) {
           updateDragRangeForY(activeDragPointerY)
         }
         delay(16L)
       }
     }
     ```
   - **اضافه کردن `pointerInput` اختصاصی به `LazyColumn` (در کنار `pointerInput` موجودِ Swipe-to-Reply و با `.onSizeChanged { lazyListHeightPx = it.height }`):**
     ```kotlin
     .onSizeChanged { lazyListHeightPx = it.height }
     .pointerInput(effectiveChatId, listState, isReversed) {
       val edgeZonePx = with(density) { 72.dp.toPx() }
       val maxScrollStepPx = with(density) { 18.dp.toPx() }
       detectDragGesturesAfterLongPress(
         onDragStart = { startOffset ->
           val hitId = findMessageIdAtY(startOffset.y, size.height)
           val msgs = latestDisplayedMessages
           val anchorIdx = msgs.indexOfFirst { it.id == hitId }
           val anchorMsg = msgs.getOrNull(anchorIdx)
           val selectable =
             anchorMsg != null &&
               anchorMsg.id > 0L &&
               !anchorMsg.isDeleted &&
               anchorMsg.messageType != "deleted" &&
               anchorMsg.messageType != "system"
           if (!selectable) {
             dragAnchorIndex = -1
             return@detectDragGesturesAfterLongPress
           }
           haptic.performHapticFeedback(HapticFeedbackType.LongPress)
           val currentSelected = latestSelectedMessageIds
           val alreadySelected = hitId in currentSelected
           dragAnchorIndex = anchorIdx
           dragBaseSelection = currentSelected
           dragSelectMode = !alreadySelected
           dragLastVisitedMsgId = hitId
           activeDragPointerY = startOffset.y
           viewModel.applyDragSelection(
             baseSelectedIds = currentSelected,
             rangeSelectableIds = setOf(hitId),
             selectRange = !alreadySelected,
           )
         },
         onDrag = { change, _ ->
           if (dragAnchorIndex < 0) return@detectDragGesturesAfterLongPress
           change.consume()
           val y = change.position.y.coerceIn(0f, size.height.toFloat())
           activeDragPointerY = y
           updateDragRangeForY(y)
           dragAutoScrollVelocity =
             when {
               y < edgeZonePx -> -maxScrollStepPx * ((edgeZonePx - y) / edgeZonePx)
               y > size.height - edgeZonePx ->
                 maxScrollStepPx * ((y - (size.height - edgeZonePx)) / edgeZonePx)
               else -> 0f
             }
         },
         onDragEnd = {
           dragAutoScrollVelocity = 0f
           activeDragPointerY = -1f
           dragAnchorIndex = -1
           dragLastVisitedMsgId = -1L
         },
         onDragCancel = {
           dragAutoScrollVelocity = 0f
           activeDragPointerY = -1f
           dragAnchorIndex = -1
           dragLastVisitedMsgId = -1L
         },
       )
     }
     ```
   - **نکته بسیار مهم برای جلوگیری از تداخل دوگانه Long-Press:**
     * اگر `onLongClick` روی `MessageBubble` و `detectDragGesturesAfterLongPress` روی `LazyColumn` هر دو با هم روی یک پیام اجرا شوند، ممکن است پیام یک بار انتخاب و بلافاصله دوباره از انتخاب خارج (Toggle) شود!
     * برای جلوگیری ۱۰۰٪ از این تداخل:
       - در `MessageBubble` (هم روی `Box` کل سطر و هم روی `Box` حباب و `RichMessageText`): وقتی ژست انتخاب با نگه‌داشتن توسط `LazyColumn` مدیریت می‌شود، `onLongClick` داخل آیتم‌ها را **غیرفعال (null)** بگذار (یا فقط `onLongClick` را در `detectDragGesturesAfterLongPress` روی `LazyColumn` نگه دار تا **یک نقطه واحد و بدون تداخل** هم Long-Press تک‌پیام و هم Long-Press + کشیدن بالا/پایین را با هم انجام دهد)!
       - به این ترتیب:
         * لمس عادی (روی حباب یا کنار حباب) → باز کردن منوی تنظیمات پیام (یا در حالت انتخاب، Toggle انتخاب آن پیام)
         * نگه‌داشتن بدون حرکت → ورود به حالت انتخاب و انتخاب همان ۱ پیام
         * نگه‌داشتن + کشیدن بالا یا پایین → انتخاب پیوسته تمام پیام‌های مسیر + Auto-Scroll در لبه‌ها!
         * کشیدن افقی بدون نگه‌داشتن → Swipe-to-Reply (۱۰۰٪ دست‌نخورده و روان!)

---

## بخش ۷ — رفع مشکل کشیده‌شدن عرض حباب پیام‌های ریپلای (`ChatDetailScreen.kt`)

### علت دقیق ریشه‌ای یافته‌شده در سورس `16c4cbf`:
- در `ChatDetailScreen.kt` خط `4246`:
  ```kotlin
  Column(modifier = Modifier.widthIn(min = 48.dp, max = effectiveMaxWidth))
  ```
- و درون آن در خط `4317` (بخش `if (message.replyTo != null)`):
  ```kotlin
  Row(modifier = Modifier.fillMaxWidth() ...)
  ```
- چون والد (`Column` خط `4246`) فاقد `Modifier.width(IntrinsicSize.Max)` است، دستور `Modifier.fillMaxWidth()` روی باکس ریپلای کل حباب را مجبور می‌کند تا حداکثر عرض مجاز (`effectiveMaxWidth` ≈ ۳۰۰dp) کش بیاید — حتی اگر هم پیام ریپلای‌شده و هم پیام پاسخ فقط یک کلمه کوتاه (مثلاً «سلام» / «خوبی؟») باشند!

### راه‌حل دقیق و بدون کرش در `ChatDetailScreen.kt` (خطوط `4245–4360`):
1. قبل از `Column` خط `4246`، این بولین را محاسبه کن (تأیید شده که `FlowRow` واکنش‌ها بیرون این `Column` است و هیچ `SubcomposeLayout`/`LazyRow`ای داخلش نیست):
   ```kotlin
   val hasFullWidthChild =
     pendingUpload != null ||
       message.media != null ||
       message.poll != null ||
       message.contact != null ||
       (!message.body.isNullOrBlank() &&
         (message.body.contains("#join=") || (allowGlassMessages && message.body.contains("[["))))
   val useIntrinsicReplyWidth = message.replyTo != null && !hasFullWidthChild
   ```
2. روی `Column` خط `4246`:
   ```kotlin
   Column(
     modifier =
       Modifier.widthIn(min = 48.dp, max = effectiveMaxWidth)
         .then(if (useIntrinsicReplyWidth) Modifier.width(IntrinsicSize.Max) else Modifier)
   )
   ```
3. روی باکس ریپلای (`if (message.replyTo != null)` خط `4315`):
   - از این Modifier استفاده کن تا در حالت متنی به اندازه محتوای واقعی حباب جمع شود و هرگز از `effectiveMaxWidth` هم بیرون نزند:
   ```kotlin
   Row(
     modifier =
       Modifier.fillMaxWidth()
         .widthIn(min = 96.dp, max = effectiveMaxWidth - 20.dp)
         .padding(bottom = 4.dp)
         .clip(ReplyQuoteShape)
         .background(if (isMine) extColors.outgoingReplyBg else extColors.incomingReplyBg)
         .clickable(onClick = onReplyClick)
         .padding(horizontal = 9.dp, vertical = 5.dp),
     verticalAlignment = Alignment.CenterVertically,
   ) {
     Box(
       modifier =
         Modifier.width(2.5.dp)
           .height(26.dp)
           .background(
             if (isMine) extColors.outgoingReplyBar else extColors.incomingReplyBar,
             ReplyBarShape,
           )
     )
     Spacer(modifier = Modifier.width(7.dp))
     Column(modifier = Modifier.widthIn(max = effectiveMaxWidth - 48.dp)) {
       // نام فرستنده + متن پیش‌نمایش ریپلای با maxLines = 1, overflow = TextOverflow.Ellipsis
     }
   }
   ```
4. **تست رفتار:**
   - ریپلای روی «سلام» با پاسخ «ممنون»: حباب دقیقاً جمع‌وجور و هم‌عرضِ همان متن کوتاه + ساعت است (دیگر تا آن‌سوی صفحه کش نمی‌آید!).
   - ریپلای روی یک پیام کوتاه با پاسخ بلند: کادر ریپلای زیبا هم‌عرض پاسخ بلند (تا سقف `effectiveMaxWidth`) می‌شود.
   - ریپلای روی یک پیام طولانی با پاسخ کوتاه «باشه»: کادر ریپلای حداکثر تا عرض حباب با `Ellipsis` نمایش داده شده و چیدمان کاملاً متعادل است.
   - برای هر دو حالت پیام دریافتی (دیگران) و ارسالی (خودم) و در چت خصوصی، گروه و کانال یکسان و بی‌نقص کار می‌کند!

---

## چک‌لیست تست و پذیرش نهایی پیش از ساخت APK (`v3.7.3`)

- [ ] **بیلد Gradle تمیز:** `./gradlew assembleDebug` بدون خطا و بدون اخطار نسخه ناسازگار Coil (`2.7.0` یکپارچه برای `coil-compose`, `coil-gif`, `coil-video`).
- [ ] **ارسال بی‌صدا:**
  - نگه‌داشتن دکمه ارسال (~۴۵۰ms) → گزینه «ارسال بدون صدا 🔕» پیام را فوری با `is_silent = true` می‌فرستد.
  - در کانال، دکمه زنگوله در کادر پایین ظاهر است و با یک لمس حالت بی‌صدا را تغییر می‌دهد.
  - در منوی سه‌نقطه بالای همه چت‌ها گزینه «ارسال بی‌صدا» موجود است و با روشن شدنش نوار کوچک بالای کادر پیام نمایش داده می‌شود.
- [ ] **تکرار بی‌نهایت گیف (Loop):**
  - باز کردن یک فایل `.gif` (و گیف ویدیویی) هم داخل حباب چت و هم در Lightbox تمام‌صفحه باعث پخش روان و تکرار بی‌نهایت پشت‌سرهم آن می‌شود (هرگز روی فریم اول متوقف نمی‌شود).
- [ ] **پیش‌نمایش تلگرامی رسانه در برابر ارسال در قالب فایل:**
  - ارسال عکس، ویدیو و گیف از تب گالری / دوربین / پنل گیف → نمایش پیش‌نمایش تصویری/ویدیویی/گیف تلگرامی مستقیم درون حباب چت.
  - ارسال همان عکس، ویدیو یا گیف از تب «فایل» (`sendAsFile = true`) → نمایش به شکل کارت فایل (`file_link`) بدون پیش‌نمایش تمام‌عرض.
- [ ] **پنل گیف در ایموجی:**
  - با لمس آیکون ایموجی، کنار ردیف ایموجی‌ها دکمه واضح `GIF` نمایش داده می‌شود؛ با لمس آن پنل گیف باز می‌شود و در پنل گیف دکمه `😊 ایموجی` برای بازگشت فوری به ایموجی‌ها وجود دارد.
  - ارسال گیف با یک لمس، جستجو، انتخاب دسته‌بندی، افزودن گیف از گالری گوشی (`+ گیف`) و ذخیره گیف از داخل چت در «گیف‌های من» کار می‌کنند.
- [ ] **لمس کنار پیام:**
  - لمس فضای خالی سمت چپ یا راست کنار هر حباب پیام (در حالت عادی) منوی تنظیمات/عملیات آن پیام را باز می‌کند.
- [ ] **نگه‌داشتن + کشیدن عمودی برای انتخاب چندتایی:**
  - نگه‌داشتن روی یک پیام و کشیدن انگشت به سمت بالا یا پایین، تمام پیام‌های مسیر را پیوسته انتخاب (و با برگرداندن انگشت لغو انتخاب) می‌کند؛ در لبه‌های بالا و پایین صفحه لیست به نرمی Auto-Scroll می‌شود؛ Swipe-to-Reply و اسکرول عادی هیچ تداخلی ندارند.
- [ ] **اصلاح عرض حباب ریپلای:**
  - پاسخ‌های ریپلای‌شده کوتاه (هم ارسالی و هم دریافتی) دیگر به‌صورت غیرعادی کشیده نمی‌شوند و عرض حباب متناسب با محتوای پیام و کوتیشن ریپلای است.
- [ ] **صفر نشت برندینگ:** هیچ نام یا دامنه آپلودر شخص ثالثی در UI یا پیام‌های خطای کاربر نمایش داده نمی‌شود.
