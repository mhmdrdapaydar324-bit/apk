# پرامپت جامع پیاده‌سازی آپلود مستقیم Pomf، پیام صوتی (وویس)، دانلود درون‌برنامه‌ای و مدیریت دانلودها در اپلیکیشن اندروید کاردینال (`v3.7.0`)

> **مخاطب پرامپت:** ایجنت برنامه‌نویسی اندروید (AI Studio / Kotlin + Jetpack Compose)  
> **پروژه:** Cardinal Messenger Android (`com.aistudio.cardinal.mrxvkp` / namespace `com.example`)  
> **پایه سورس بررسی‌شده:** commit `b5b33fd` (`versionCode = 362`, `versionName = "3.6.2"`) — کاملاً سازگار با بهینه‌سازی‌های Fast-Scroll نسخه `v3.6.3` (در صورت اعمال قبلی، هیچ‌کدام از بهینه‌سازی‌های Fast-Scroll نباید بازگردانی شوند).  
> **هماهنگ با بک‌اند و وب کاردینال:** `v3.6.0` (پشتیبانی کامل از `voice_link` / `is_voice` / `duration_sec` / `waveform` / `media_filename` / `media_size_bytes` و سرویس `pomf.lain.la`).

---

## قوانین و خطوط قرمز اجباری (CRITICAL CONSTRAINTS)

1. **ممنوعیت کامل Python:** به هیچ عنوان از Python، Chaquopy، اسکریپت‌های خارجی یا کتابخانه غیربومی استفاده **نکنید**. تمام منطق آپلود روی `pomf.lain.la` باید **۱۰۰٪ بومی با Kotlin + OkHttp + Moshi** پیاده‌سازی شود.
2. **دست نزدن به امضا و بیلد:** بخش `signingConfigs` و `buildTypes` در `app/build.gradle.kts` را به هیچ وجه حذف یا تغییر **ندهید** (تنها `versionCode = 370` و `versionName = "3.7.0"` را به‌روزرسانی کنید).
3. **رفتار دقیق دکمه میکروفون ↔ ارسال:**
   - وقتی کاربر **هیچ متنی تایپ نکرده** (`draftTextSnapshot.isEmpty()`) و در حالت ویرایش پیام نیست و Slow-Mode فعال نیست، دکمه دایره‌ای سمت راست کادر پیام (`chat_send_button`) باید **آیکون میکروفون (`Icons.Rounded.Mic`)** را نمایش دهد و برای ضبط و ارسال وویس عمل کند.
   - به محض اینکه کاربر **حتی یک کاراکتر کوچک** تایپ کرد (`draftTextSnapshot.isNotEmpty()`)، آیکون بلافاصله با انیمیشن نرم به **آیکون ارسال (`Icons.AutoMirrored.Rounded.Send`)** تبدیل شود.
4. **دانلود درون‌برنامه‌ای در اندروید:** دانلود عکس، ویدیو، وویس و فایل در اپلیکیشن اندروید نباید کاربر را با `Intent(ACTION_VIEW, remoteUrl)` به مرورگر پرتاب کند؛ بلکه باید **داخل خود اپلیکیشن** با نوار/دایره پیشرفت، امکان لغو، ذخیره‌سازی منظم در حافظه اختصاصی اپ و باز کردن/اشتراک‌گذاری از طریق `FileProvider` انجام شود.
5. **بخش «مدیریت دانلودها و فایل‌ها» در تنظیمات:** در صفحه `ProfileAndSettingsScreen.kt` یک بخش کامل برای مشاهده حجم تفکیکی، لیست فایل‌های دانلودشده، پاکسازی کش/فایل‌ها و تنظیمات دانلود خودکار اضافه شود.
6. **تم، فونت و RTL:** تمام صفحات، شیت‌ها، دیالوگ‌ها و پیام‌های خطا باید **کاملاً فارسی، راست‌چین (RTL)** و هماهنگ با `LocalCardinalColors.current` (تم روشن و تیره) باشند.
7. **حفظ کامل امکانات فعلی:** قابلیت ارسال لینک مستقیم (URL)، زمان‌بندی پیام (نگه‌داشتن ۲ ثانیه‌ای دکمه ارسال هنگام وجود متن)، حالت آهسته (Slow-Mode)، ریپلای، ویرایش، فوروارد، نظرسنجی، کش Room (`CachedMessageEntity`) و عملکرد روان اسکرول چت نباید آسیب ببیند.

---

## بخش ۱: مانیفست و `FileProvider` + نسخه اپلیکیشن

### ۱.۱. فایل `app/build.gradle.kts`
- تنها مقادیر نسخه را در `defaultConfig` به شکل زیر تغییر دهید (به `signingConfigs` و بقیه تنظیمات دست نزنید):
  ```kotlin
  versionCode = 370
  versionName = "3.7.0"
  ```
- بررسی کنید که `androidx.compose.material:material-icons-extended` در `dependencies` موجود باشد (برای آیکون‌های `Mic`, `Stop`, `Delete`, `Download`, `Folder`, `AudioFile`, `PlayArrow`, `Pause`, `Share`, `SaveAlt`, `Cancel`).

### ۱.۲. فایل `app/src/main/AndroidManifest.xml`
1. مجوز ضبط صدا را اضافه کنید:
   ```xml
   <uses-permission android:name="android.permission.RECORD_AUDIO" />
   ```
2. داخل تگ `<application>` یک `FileProvider` ثبت کنید تا فایل‌های دانلودشده درون‌برنامه‌ای بدون `FileUriExposedException` قابل باز شدن یا اشتراک‌گذاری با سایر اپ‌ها باشند:
   ```xml
   <provider
       android:name="androidx.core.content.FileProvider"
       android:authorities="${applicationId}.fileprovider"
       android:exported="false"
       android:grantUriPermissions="true">
       <meta-data
           android:name="android.support.FILE_PROVIDER_PATHS"
           android:resource="@xml/cardinal_file_paths" />
   </provider>
   ```

### ۱.۳. فایل جدید `app/src/main/res/xml/cardinal_file_paths.xml`
```xml
<?xml version="1.0" encoding="utf-8"?>
<paths>
    <files-path name="cardinal_downloads" path="cardinal_downloads/" />
    <cache-path name="cardinal_temp" path="cardinal_temp/" />
</paths>
```

---

## بخش ۲: به‌روزرسانی مدل‌های API و سازگاری با بک‌اند v3.6.0

### ۲.۱. فایل `app/src/main/java/com/example/data/model/ApiModels.kt`
1. به `MediaDto` فیلدهای اختیاری وویس (با مقادیر پیش‌فرض سازگار با کش قدیمی Room) را اضافه کنید:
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
     @Json(name = "duration_sec") val durationSec: Int? = null,
     val waveform: List<Int>? = null,
   ) {
     val isAudioOrVoice: Boolean
       get() {
         if (isVoice) return true
         val ext = format?.lowercase()?.trim()
           ?: filename?.substringAfterLast('.', "")?.lowercase()?.trim()
           ?: url.substringBefore('?').substringAfterLast('.', "").lowercase().trim()
         return ext in AUDIO_EXTENSIONS
       }

     companion object {
       private val AUDIO_EXTENSIONS = setOf("m4a", "ogg", "opus", "mp3", "wav", "aac", "flac", "mid", "midi")
     }
   }
   ```
   > **توجه درباره Room:** چون `CachedMessageEntity` فقط رشته JSON کامل پیام (`messageJson: String`) را نگه می‌دارد و تمام فیلدهای جدید دارای مقدار پیش‌فرض هستند، نیازی به تغییر نسخه `CardinalDatabase` یا Migration نیست و پیام‌های کش‌شده قبلی بدون خطا deserialize می‌شوند.

2. به `SendMessageRequest` فیلدهای متادیتای آپلود و وویس را اضافه کنید (بک‌اند `MessageController.php` v3.6.0 دقیقاً همین کلیدها را دریافت و ذخیره می‌کند):
   ```kotlin
   @JsonClass(generateAdapter = true)
   data class SendMessageRequest(
     @Json(name = "message_type") val messageType: String = "text",
     val body: String? = null,
     @Json(name = "media_url") val mediaUrl: String? = null,
     @Json(name = "media_filename") val mediaFilename: String? = null,
     @Json(name = "media_size_bytes") val mediaSizeBytes: Long? = null,
     @Json(name = "is_voice") val isVoice: Boolean? = null,
     @Json(name = "duration_sec") val durationSec: Int? = null,
     val waveform: List<Int>? = null,
     @Json(name = "contact_user_id") val contactUserId: Long? = null,
     @Json(name = "reply_to_id") val replyToId: Long? = null,
     @Json(name = "is_silent") val isSilent: Boolean = false,
     @Json(name = "scheduled_at") val scheduledAt: String? = null,
     @Json(name = "client_msg_id") val clientMsgId: String? = null,
   )
   ```

3. در `app/src/main/java/com/example/util/Formatters.kt`: در تابع خلاصه/پیش‌نمایش پیام (برای لیست چت‌ها و ریپلای)، اگر `msg.media?.isVoice == true` بود عبارت `🎤 پیام صوتی` (و در صورت وجود `durationSec` مانند `🎤 پیام صوتی (0:14)`) نمایش داده شود.

---

## بخش ۳: سرویس آپلود بومی `pomf.lain.la` در Kotlin (بدون Python)

### فایل جدید: `app/src/main/java/com/example/data/media/PomfUploadService.kt`

یک کلاس تمیز و thread-safe به زبان **Kotlin + OkHttp + Moshi** بسازید که دقیقاً منطبق با قوانین و رفتار تست‌شده سرویس `https://pomf.lain.la/upload.php` باشد:

#### مشخصات فنی دقیق:
- **Endpoint:** `https://pomf.lain.la/upload.php`
- **Base URL برای لینک‌های نسبی:** `https://pomf.lain.la/`
- **Multipart field name:** `"files[]"`
- **سقف حجم:** `1_073_741_824L` بایت (`1 GiB`)
- **Headers الزامی:**
  - `User-Agent`: `"Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"`
  - `Referer`: `"https://pomf.lain.la/"`
  - `Accept`: `"application/json"`
- **تایم‌اوت‌های اختصاصی OkHttpClient برای آپلود فایل بزرگ:**
  - `connectTimeout = 25s`, `writeTimeout = 300s`, `readTimeout = 300s`, `callTimeout = 0` (یا `360s`)، بدون `HttpLoggingInterceptor.Level.BODY` (تا رم هنگام آپلود فایل‌های بزرگ منفجر نشود!).

#### لیست دقیق پسوندها (همسان با تست واقعی `pomf.lain.la` و بک‌اند PHP v3.6.0):
- **`ALLOWED_EXTENSIONS`:**
  ```kotlin
  val ALLOWED_EXTENSIONS: Set<String> = setOf(
    // Images
    "png", "jpg", "jpeg", "gif", "webp", "bmp", "ico", "tif", "tiff", "avif", "heic",
    // Video
    "mp4", "webm", "mov", "mkv", "avi", "m4v", "3gp", "wmv", "mpg", "mpeg", "flv",
    // Audio & Voice
    "mp3", "wav", "ogg", "flac", "m4a", "opus", "aac", "mid", "midi",
    // Documents & Data
    "pdf", "txt", "md", "csv", "json", "xml", "ppt", "pptx", "odt", "ods", "rtf",
    "epub", "mobi", "azw3", "log", "yaml", "yml", "toml", "ini",
    // Archives & Disk Images
    "7z", "tar", "gz", "bz2", "xz", "iso", "dmg", "bin", "torrent",
    // Fonts, Design, 3D, DB & Code
    "ttf", "otf", "woff", "woff2", "psd", "blend", "obj", "stl",
    "sqlite3", "db", "asp", "c", "cpp", "go", "rs", "lua",
  )
  ```
- **`BLOCKED_EXTENSIONS`:**
  ```kotlin
  val BLOCKED_EXTENSIONS: Set<String> = setOf(
    "svg",
    "doc", "docx", "xls", "xlsx",
    "zip", "rar",
    "html", "htm", "xhtml", "php", "jsp",
    "js", "css", "py", "sh", "bat", "java",
    "exe", "dll", "jar", "scr", "msi", "apk", "deb",
    "dat", "ts",
  )
  ```

#### اعتبارسنجی پیش از ارسال (`validateFile(filename, sizeBytes)`):
1. فایل خالی (`sizeBytes <= 0L`) → خطای فارسی: `"فایل انتخاب‌شده خالی است."`
2. حجم بیش از `1 GiB` → خطای فارسی با نمایش حجم به مگابایت/گیگابایت: `"حجم فایل بیش از سقف مجاز ۱ گیگابایت سرویس pomf.lain.la است."`
3. بدون پسوند (`ext.isEmpty()`) → خطای فارسی: `"فایل پسوند ندارد؛ سرویس آپلود فایل‌های بدون پسوند را قبول نمی‌کند."`
4. پسوند در `BLOCKED_EXTENSIONS` → خطای فارسی: `"پسوند .$ext روی سرور pomf.lain.la مجاز نیست و رد می‌شود. برای اسناد یا فایل‌های فشرده از .pdf یا .7z استفاده کنید."`
5. پسوند خارج از `ALLOWED_EXTENSIONS` (ولی خارج از `BLOCKED_EXTENSIONS`) → **مجاز با هشدار غیرمسدودکننده** (هشدار در UI نمایش داده شود اما کاربر بتواند آپلود را امتحان کند).

#### استریم واقعی با گزارش پیشرفت و پشتیبانی لغو (Zero-OOM):
- یک کلاس `StreamingProgressRequestBody(contentResolver/file, mimeType, totalBytes, onProgress)` بسازید که از `RequestBody` ارث ببرد، `contentLength()` را برگرداند و در `writeTo(sink: BufferedSink)` فایل را با بافر `64 KiB` بخواند و حین نوشتن `onProgress((written.toFloat() / totalBytes).coerceIn(0f, 1f))` را با throttle (مثلاً هر 50ms یا هر 1%) صدا بزند.
- متد suspend:
  ```kotlin
  suspend fun uploadUri(
    context: Context,
    uri: Uri,
    isVoice: Boolean = false,
    onProgress: (Float) -> Unit = {},
  ): PomfUploadResult

  suspend fun uploadFile(
    file: File,
    displayName: String = file.name,
    mimeType: String? = null,
    isVoice: Boolean = false,
    onProgress: (Float) -> Unit = {},
  ): PomfUploadResult
  ```
- از `suspendCancellableCoroutine` (یا `Dispatchers.IO` با `invokeOnCancellation { call.cancel() }`) استفاده کنید تا وقتی کاربر دکمه «لغو آپلود» را زد، اتصال OkHttp همان لحظه قطع شود.
- استخراج نام و حجم واقعی از `ContentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), ...)`؛ اگر نام فایل پسوند نداشت، از `MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)` پسوند را بسازید.

#### پارس پاسخ JSON و مدیریت خطاها:
- ساختار JSON پاسخ:
  ```json
  {"success": true, "files": [{"url": "https://pomf.lain.la/f/abc123.png", "name": "...", "size": 12345}]}
  ```
  یا در خطا:
  ```json
  {"success": false, "errorcode": 400, "description": "File not permitted"}
  ```
- کد `429` → `"خطای ۴۲۹: سرور pomf.lain.la به دلیل تعداد زیاد درخواست موقتاً محدود کرده است. کمی صبر کنید و دوباره امتحان کنید."`
- کد `403` → `"خطای ۴۰۳: دسترسی آپلود توسط سرور pomf.lain.la رد شد."`
- اگر `url` با `http://` یا `https://` شروع نشد، `"https://pomf.lain.la/" + url.trimStart('/')` را جایگزین کنید.
- تعیین خودکار `messageType`:
  - اگر `isVoice == true` → `"voice_link"` (سرور `file_link` + متادیتای `is_voice = true` ذخیره می‌کند)
  - تصاویر (`png, jpg, jpeg, gif, webp, bmp, ico, tif, tiff, avif, heic`) → `"image_link"`
  - ویدیوها (`mp4, webm, mov, mkv, avi, m4v, 3gp, wmv, mpg, mpeg, flv`) → `"video_link"`
  - سایر موارد (صوت، PDF، آرشیو، اسناد، کد) → `"file_link"`

---

## بخش ۴: ضبط‌کننده و پخش‌کننده بومی پیام صوتی (وویس)

### ۴.۱. فایل جدید: `app/src/main/java/com/example/data/media/VoiceRecorderManager.kt`
- وظیفه: ضبط تمیز پیام صوتی با `MediaRecorder` در مسیر `context.cacheDir/cardinal_temp/voice_<timestamp>.m4a`.
- تنظیمات ضبط سازگار با هم **اندروید** و هم **وب** و هم **`pomf.lain.la`**:
  - `AudioSource.MIC`
  - `OutputFormat.MPEG_4`
  - `AudioEncoder.AAC`
  - `AudioSamplingRate = 44100`, `AudioEncodingBitRate = 64000`, `AudioChannels = 1`
  - برای `Build.VERSION.SDK_INT >= Build.VERSION_CODES.S` از `MediaRecorder(context)` و برای زیر API 31 از `MediaRecorder()` استفاده شود.
- نمونه‌برداری زنده برای نمایش موج صوتی و ذخیره `waveform`:
  - در حین ضبط، یک coroutine هر `120ms` مقدار `mediaRecorder.maxAmplitude` را بخواند، به بازه `10..100` نرمال‌سازی کند و در لیست `rawAmplitudes` ذخیره کند، و یک `StateFlow<VoiceRecordingUiState>` شامل `isRecording`, `elapsedSec`, `liveAmplitude` (برای انیمیشن موج زنده در نوار ضبط) منتشر کند.
  - هنگام توقف (`stopAndCollect()`): آرایه `rawAmplitudes` را به **۲۸ میله (`List<Int>`)** downsample کند و نتیجه `RecordedVoiceFile(file, durationSec, waveform)` را برگرداند.
  - اگر زمان ضبط کمتر از ۱ ثانیه بود یا فایل کوچک‌تر از `512` بایت بود، فایل را حذف کند و پیام `"زمان ضبط پیام صوتی بسیار کوتاه بود."` نمایش داده شود.
  - سقف ایمن ضبط: حداکثر ۵ دقیقه (`300` ثانیه) با توقف خودکار.
  - در `cancel()` و هر Exception، `MediaRecorder` را با `runCatching { stop(); reset(); release() }` آزاد کرده و فایل موقت را پاک کند.

### ۴.۲. فایل جدید: `app/src/main/java/com/example/data/media/VoicePlayerManager.kt`
- singleton متصل به `CardinalApplication` تا همزمان فقط **یک** پیام صوتی پخش شود و اگر کاربر حین پخش اسکرول کرد یا روی وویس دیگری زد، قبلی تمیز متوقف شود.
- وضعیت reactive از طریق `StateFlow<VoicePlaybackState>`:
  ```kotlin
  data class VoicePlaybackState(
    val activeMessageId: Long? = null,
    val activeUrl: String? = null,
    val isPlaying: Boolean = false,
    val isBufferingOrDownloading: Boolean = false,
    val positionMs: Int = 0,
    val durationMs: Int = 0,
    val playbackSpeed: Float = 1.0f, // 1.0f -> 1.5f -> 2.0f
  )
  ```
- **یکپارچه‌سازی با `CardinalDownloadManager`:**
  - وقتی کاربر روی دکمه پخش یک پیام صوتی می‌زند، ابتدا بررسی شود آیا فایل آن از طریق `CardinalDownloadManager` دانلود و کش شده است یا نه.
  - اگر دانلود نشده بود → ابتدا به صورت درون‌برنامه‌ای در پوشه `cardinal_downloads/voices/` دانلود شود (با نمایش پیشرفت روی دکمه Play) و بلافاصله پس از دانلود از **فایل محلی** با `MediaPlayer` پخش شود!
  - پشتیبانی از `seekTo(fraction: Float)` هنگام لمس روی نوار Waveform و تغییر سرعت پخش (`playbackParams.setSpeed(speed)` روی API 23+).
  - درخواست و آزادسازی `AudioFocus` (`AudioManager.requestAudioFocus`) تا هنگام پخش وویس موزیک گوشی به صورت مؤدبانه Pause شود.

---

## بخش ۵: دکمه هوشمند میکروفون ↔ ارسال و UI ضبط وویس و آپلود در `ChatDetailScreen.kt`

### ۵.۱. تغییر دکمه `chat_send_button` (خطوط ~۵۱۸۰ تا ۵۳۱۰ `ChatDetailScreen.kt`)
الگوی دقیق رفتار دکمه دایره‌ای سمت راست کادر پیام:
1. شرط حالت‌ها:
   ```kotlin
   val waitSec = slowModeWaitSeconds
   val hasAnyChar = draftTextSnapshot.isNotEmpty()
   val isVoiceMode = !hasAnyChar && !isEditing && waitSec == 0
   val canTapSend = draftTextSnapshot.isNotBlank() && waitSec == 0
   ```
   > **دقت بسیار بالا:** برای تغییر آیکون از میکروفون به ارسال، `draftTextSnapshot.isNotEmpty()` را چک کنید تا **به محض تایپ حتی یک کاراکتر کوچک** (حتی یک نقطه یا حرف یا ایموجی) آیکون فوراً از میکروفون (`Icons.Rounded.Mic`) به ارسال (`Icons.AutoMirrored.Rounded.Send`) تغییر کند!
2. رنگ پس‌زمینه و آیکون دکمه:
   - در حالت `isVoiceMode`: پس‌زمینه متمایز و خوانا (مثلاً `sendFabColor.copy(alpha = 0.16f)` در تم تیره یا `sendFabColor.copy(alpha = 0.14f)` در تم روشن با `tint = sendFabColor`) تا واضح باشد دکمه فعال و آماده ضبط وویس است.
   - در حالت وجود متن (`hasAnyChar`): پس‌زمینه `sendFabColor` و آیکون سفید `Icons.AutoMirrored.Rounded.Send`.
   - استفاده از `AnimatedContent(targetState = isVoiceMode, ...)` با انیمیشن سریع (`tween(140)`) `fadeIn + scaleIn` و `fadeOut + scaleOut` برای تغییر نرم بین آیکون میکروفون و ارسال.
3. عملکرد لمس / نگه‌داشتن:
   - **وقتی `isVoiceMode == true`:**
     - با لمس (`onClick` / tap کوتاه) دکمه میکروفون:
       - ابتدا بررسی مجوز `Manifest.permission.RECORD_AUDIO`. اگر نداشت، درخواست مجوز از طریق `rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission())`؛ اگر کاربر مجوز داد بلافاصله ضبط شروع شود؛ اگر رد کرد یک پیام فارسی راهنما در Snackbar نمایش داده شود.
       - در صورت داشتن مجوز → `voiceRecorder.start()` صدا زده شود و کادر پایین به **نوار ضبط وویس (`VoiceRecordingComposerBar`)** تغییر کند!
     - در حالت `isVoiceMode` حلقه `hold-to-schedule` (نگه‌داشتن ۲ ثانیه‌ای برای ارسال زمان‌بندی‌شده) فعال **نشود** (زمان‌بندی فقط وقتی متن وجود دارد اجرا شود).
   - **وقتی `hasAnyChar == true` یا `isEditing == true`:**
     - دقیقاً رفتار قبلی حفظ شود: لمس کوتاه ارسال پیام/ذخیره ویرایش، و نگه‌داشتن ۲ ثانیه‌ای (در حالت غیر ویرایش و غیرخالی) باز کردن زمان‌بندی پیام!

### ۵.۲. نوار ضبط پیام صوتی (`VoiceRecordingComposerBar`) در `ChatDetailScreen.kt`
وقتی `voiceRecState.isRecording` یا `isUploadingVoice` فعال است، جایگزین ردیف کادر متن در پایین صفحه شود:
- سمت راست (Start در RTL): دکمه دایره‌ای **ارسال وویس** (آیکون ارسال / هنگام آپلود نمایش `CircularProgressIndicator` با درصد پیشرفت).
- وسط: نقطه قرمز پالس‌دار (`animateFloat` تکرارشونده) + تایمر زنده (`0:00` با فونت tabular/LTR) + نمایشگر کوچک موج صوتی زنده (۵ تا ۹ میله واکنش‌گرا به `voiceRecState.liveAmplitude`) یا متن `"در حال آپلود وویس روی Pomf... ۴۵٪"`.
- سمت چپ (End در RTL): دکمه متنی/آیکونی **«لغو»** (قرمز ملایم) برای حذف و لغو ضبط یا لغو آپلود.
- در `DisposableEffect(chatId)`: هنگام خروج از صفحه چت یا تغییر چت، اگر ضبط در حال اجراست با `voiceRecorder.cancel()` تمیز متوقف شود.

### ۵.۳. ارتقای `SendLinkMediaDialog` (دکمه سنجاق در `ChatDetailScreen.kt`)
دیالوگ `SendLinkMediaDialog` را به یک دیالوگ یا `ModalBottomSheet` دوتبه مدرن ارتقا دهید:
- **تب ۱ (پیش‌فرض): «آپلود فایل (Pomf)»**
  - توضیح کوتاه: `"آپلود مستقیم و ایمن روی pomf.lain.la (تا ۱ گیگابایت • بدون ذخیره دائمی روی سرور)"`
  - دو دکمه انتخاب سریع یا یک کارت انتخاب فایل (`ActivityResultContracts.OpenDocument()` با `arrayOf("*/*")`) + یک دکمه سریع انتخاب عکس/ویدیو از گالری (`ActivityResultContracts.PickVisualMedia()`).
  - پس از انتخاب فایل:
    - اعتبارسنجی فوری با `PomfUploadService.validateFile(...)`
    - نمایش کارت فایل انتخاب‌شده (نام فایل، حجم، پسوند، دکمه تغییر/حذف)
    - در صورت نامعتبر بودن پسوند (مثل `.zip` یا `.docx` یا `.apk`) نمایش جعبه خطای واضح قرمز با پیشنهاد دقیق (`.pdf` یا `.7z`) و غیرفعال کردن دکمه ارسال
    - در صورت پسوند تست‌نشده، نمایش جعبه هشدار زرد غیرمسدودکننده
  - فیلد کپشن اختیاری (`OutlinedTextField`)
  - حین آپلود: نمایش `LinearProgressIndicator(progress = { uploadProgress })` + درصد (`42%`) + دکمه **«لغو آپلود»**
  - پس از تکمیل آپلود: فراخوانی `viewModel.sendUploadedMedia(result, caption)` و بستن خودکار شیت! همچنین اگر فایل تصویر/وویس بود، به صورت هوشمند می‌توان کپی یا مسیر محلی را در `CardinalDownloadManager` ثبت کرد تا برای خود فرستنده فوری و بدون دانلود مجدد باز شود.
- **تب ۲: «لینک مستقیم (URL)»**
  - حفظ کامل تمام قابلیت‌های فعلی (ورود لینک http/https، انتخاب نوع خودکار/تصویر/ویدیو/فایل، کپشن اختیاری و فراخوانی `viewModel.sendMediaLink(...)`).

### ۵.۴. متدهای جدید در `ChatViewModel.kt`
```kotlin
fun sendUploadedMedia(
  mediaUrl: String,
  messageType: String,
  filename: String,
  sizeBytes: Long,
  caption: String?,
)

fun sendVoiceMessage(
  mediaUrl: String,
  filename: String,
  sizeBytes: Long,
  durationSec: Int,
  waveform: List<Int>,
  localTempFile: File? = null,
)
```
- هر دو متد `SendMessageRequest` را با کلیدهای جدید (`mediaFilename`, `mediaSizeBytes`, `isVoice`, `durationSec`, `waveform`, `replyToId`, `isSilent`, `clientMsgId`) ارسال کنند، پیام برگردانده‌شده از سرور را به لیست پیام‌ها اضافه و در Room کش کنند، و در مورد وویس اگر `localTempFile` موجود بود آن را با `downloadManager.registerPreDownloadedFile(mediaUrl, localTempFile, filename, DownloadCategory.VOICE)` در کش دانلود محلی ثبت کنند تا خود فرستنده بدون مصرف مجدد اینترنت قادر به پخش آن باشد!

---

## بخش ۶: سیستم دانلود درون‌برنامه‌ای (`CardinalDownloadManager`) و ارتقای `LinkMediaCard`

### ۶.۱. فایل جدید: `app/src/main/java/com/example/data/media/CardinalDownloadManager.kt`
به عنوان یک singleton در `CardinalApplication` (`lateinit var downloadManager: CardinalDownloadManager`) نمونه‌سازی شود تا در کل برنامه (چت‌ها + تنظیمات) وضعیت زنده و یکپارچه داشته باشد.

#### ساختار پوشه‌بندی اختصاصی درون اپ:
```
<context.filesDir>/cardinal_downloads/
├── images/
├── voices/
├── videos/
├── files/
└── downloads_index.json
```

#### مدل داده و وضعیت زنده:
```kotlin
enum class DownloadCategory(val folderName: String, val persianLabel: String) {
  IMAGE("images", "تصاویر"),
  VOICE("voices", "پیام‌های صوتی"),
  VIDEO("videos", "ویدیوها"),
  FILE("files", "سایر فایل‌ها"),
}

@JsonClass(generateAdapter = true)
data class DownloadedFileRecord(
  val id: String,               // SHA-256 کوتاه از URL
  val url: String,
  val localPath: String,
  val fileName: String,
  val mimeType: String,
  val category: DownloadCategory,
  val sizeBytes: Long,
  val downloadedAtMs: Long,
  val chatTitle: String? = null,
)

sealed interface DownloadState {
  data object Idle : DownloadState
  data class Downloading(val progress: Float, val bytesRead: Long, val totalBytes: Long) : DownloadState
  data class Completed(val record: DownloadedFileRecord) : DownloadState
  data class Failed(val message: String) : DownloadState
}
```
- انتشار دو `StateFlow`:
  1. `val recordsFlow: StateFlow<List<DownloadedFileRecord>>` (لیست کل فایل‌های دانلودشده، مرتب‌شده از جدید به قدیم؛ هنگام لود اولیه وجود فیزیکی فایل‌ها را روی دیسک verify کند و رکوردهای حذف‌شده را پاکسازی کند).
  2. `val activeTasksFlow: StateFlow<Map<String, DownloadState>>` (کلید: URL یا `id`، برای نمایش زنده درصد پیشرفت دانلود در چت و در تنظیمات!).

#### قابلیت‌های کلیدی `CardinalDownloadManager`:
1. **`download(url, suggestedFileName, mimeType, category, chatTitle)`:**
   - اگر فایل از قبل دانلود شده و روی دیسک موجود است، بلافاصله `Completed(record)` برگرداند (صفر دانلود تکراری!).
   - اگر هم‌اکنون در حال دانلود همان URL هستیم، دانلود موازی تکراری شروع نکند.
   - دانلود استریمی روی `Dispatchers.IO` با OkHttp (`User-Agent` استاندارد و `followRedirects = true`) در فایل موقت `.part` و سپس `renameTo(finalFile)` به صورت اتمیک (تا اگر دانلود نصفه ماند، فایل خراب در حافظه ذخیره نشود!).
   - ثبت `Call` فعال در `ConcurrentHashMap<String, Call>` تا متد `cancelDownload(url)` بتواند در هر لحظه دانلود را لغو و فایل `.part` را پاک کند.
2. **`getDownloadedRecord(url): DownloadedFileRecord?`** (بررسی سریع و O(1) با نقشه حافظه برای اینکه در حین اسکرول چت **هیچ I/O روی Main Thread رخ ندهد**!).
3. **`openDownloadedFile(context, record)`:**
   - ساخت URI امن با `FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(record.localPath))`
   - اجرای `Intent(Intent.ACTION_VIEW)` با `setDataAndType(uri, resolvedMime)` و `FLAG_GRANT_READ_URI_PERMISSION | FLAG_ACTIVITY_NEW_TASK` درون `runCatching` (در صورت نبودن اپ مناسب، پیام فارسی `"برنامه‌ای برای باز کردن این نوع فایل روی گوشی شما یافت نشد."` نمایش داده شود).
4. **`shareDownloadedFile(context, record)`:** اشتراک‌گذاری با `Intent.ACTION_SEND` و `FileProvider`.
5. **`exportToPublicDeviceStorage(context, record): Result<String>`:**
   - گزینه اختیاری «ذخیره در گالری / پوشه Downloads گوشی»:
     - برای `Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q` (اندروید ۱۰ به بالا): استفاده از `MediaStore.Downloads.EXTERNAL_CONTENT_URI` (یا `MediaStore.Images.Media.EXTERNAL_CONTENT_URI` برای تصاویر و `MediaStore.Video.Media.EXTERNAL_CONTENT_URI` برای ویدیوها) با `RELATIVE_PATH = Environment.DIRECTORY_DOWNLOADS + "/Cardinal"` یا `Pictures/Cardinal` — **بدون نیاز به هیچ مجوز Storage!**
     - برای API 24–28: کپی به `context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)` یا استفاده از `ACTION_CREATE_DOCUMENT`.
6. **مدیریت و پاکسازی:**
   - `deleteRecord(id: String)` (حذف فایل از دیسک + حذف از ایندکس)
   - `deleteByCategory(category: DownloadCategory)`
   - `clearAllDownloads()`
   - `clearImageCache(context)` (پاکسازی کش دیسک و حافظه Coil `cardinal_image_cache_v3`)
   - `computeStorageSummary(context): StorageSummary` (محاسبه حجم هر ۴ دسته + حجم کش تصاویر Coil + تعداد کل فایل‌ها در `Dispatchers.IO`)
   - `applyRetentionPolicyIfNeeded(policyDays, maxTotalMb)` (اجرای سبک و غیرمسدودکننده پس از بالا آمدن اپ در `Dispatchers.IO` برای پاکسازی خودکار فایل‌های قدیمی‌تر از بازه انتخابی کاربر).

### ۶.۲. ارتقای `LinkMediaCard` در `app/src/main/java/com/example/ui/components/CardinalComponents.kt`
1. **حالت وویس / فایل صوتی (`media.isAudioOrVoice`):**
   - کامپوزابل اختصاصی `VoiceMessageCard(messageId, media, isInOutgoingBubble, textColor, metaColor, downloadManager, voicePlayerManager)`:
     - دکمه دایره‌ای سمت راست (Start در RTL):
       - اگر دانلود نشده: آیکون دانلود (`Icons.Rounded.Download`) — با لمس، دانلود درون‌برنامه‌ای شروع و بلافاصله پس از اتمام پخش می‌شود!
       - هنگام دانلود: `CircularProgressIndicator(progress = { ... })` + آیکون ضربدر وسط برای لغو دانلود!
       - پس از دانلود: آیکون `PlayArrow` / `Pause`!
     - وسط: نوار **Waveform تعاملی (۲۸ میله)** با `Canvas` سبک (بدون ساخت ۲۸ کامپوزابل جدا تا سرعت اسکرول چت `v3.6.3` ۱۰۰٪ حفظ شود!)؛ رنگ میله‌های پخش‌شده پررنگ‌تر؛ با لمس روی `Canvas` (`pointerInput` tap/drag) زمان پخش به همان نقطه منتقل شود (`voicePlayer.seekTo(fraction)`).
     - زیر موج: مدت زمان (`0:14` یا `0:05 / 0:14`) + حجم فایل + دکمه کوچک سرعت پخش (`1x` / `1.5x` / `2x`) + آیکون کوچک منوی سه‌نقطه (ذخیره در گوشی، اشتراک‌گذاری، حذف فایل دانلودشده).
2. **حالت فایل، ویدیو و تصویر (جایگزینی `ACTION_VIEW(remoteUrl)` با دانلود درون‌برنامه‌ای):**
   - به جای باز کردن لینک در مرورگر، وضعیت `downloadState` را از `downloadManager.activeTasksFlow` و `downloadManager.recordsFlow` بخوانید:
     - **حالت `Idle` (دانلود نشده):** دکمه دانلود درون‌برنامه‌ای با نمایش حجم فایل و پسوند؛ برای تصاویر همچنان می‌توان با یک لمس تصویر را داخل اپ دانلود و نمایش داد (و کش محلی کرد تا آفلاین هم نمایش داده شود!).
     - **حالت `Downloading(progress)`:** نمایش دایره پیشرفت (`CircularProgressIndicator`) + درصد پیشرفت + حجم دریافت‌شده (`1.4 MB / 5.2 MB`) + دکمه **لغو**!
     - **حالت `Completed(record)`:**
       - نشانگر سبز کوچک `"دانلودشده"`
       - برای **تصویر**: نمایش تصویر مستقیم از `File(record.localPath)` (در Lightbox تمام‌صفحه هم دکمه‌های **«ذخیره در گالری»** و **«اشتراک‌گذاری»** اضافه شود!).
       - برای **ویدیو / فایل**: لمس روی کارت → باز کردن مستقیم فایل محلی از طریق `downloadManager.openDownloadedFile(context, record)` (با `FileProvider`)! + آیکون‌های سریع «اشتراک‌گذاری» و «ذخیره در Downloads گوشی».
     - **حالت `Failed(message)`:** نمایش پیام خطای کوتاه فارسی + دکمه «تلاش مجدد».

---

## بخش ۷: تنظیمات دانلود خودکار و بخش «مدیریت دانلودها و فایل‌ها» در `ProfileAndSettingsScreen.kt`

### ۷.۱. ذخیره تنظیمات دانلود در `app/src/main/java/com/example/data/local/SessionPreferences.kt`
کلیدهای جدید در `DataStore<Preferences>` (با مقادیر پیش‌فرض صرفه‌جویانه‌ در مصرف اینترنت):
- `AUTO_DOWNLOAD_IMAGES_WIFI` (`Boolean`, پیش‌فرض `true`)
- `AUTO_DOWNLOAD_VOICE_WIFI` (`Boolean`, پیش‌فرض `true`)
- `AUTO_DOWNLOAD_MOBILE_DATA` (`Boolean`, پیش‌فرض `false`)
- `AUTO_DOWNLOAD_MAX_MB` (`Int`, پیش‌فرض `5` — گزینه‌ها: `1`, `5`, `15`, `50` مگابایت)
- `DOWNLOAD_RETENTION_DAYS` (`Int`, پیش‌فرض `0` یعنی «همیشه» — گزینه‌ها: `0` همیشه، `7` هفت روز، `30` سی روز)

همچنین در `MainViewModel.kt` یک `StateFlow<DownloadPreferences>` و متدهای setter مربوطه را expose کنید.

### ۷.۲. اضافه کردن بخش جدید در `app/src/main/java/com/example/ui/screens/ProfileAndSettingsScreen.kt`
در صفحه تنظیمات، یک بخش برجسته و مرتب با عنوان **«مدیریت دانلودها و فایل‌ها»** (با آیکون `Icons.Rounded.Folder` / `Icons.Rounded.Download`) اضافه کنید که شامل موارد زیر باشد:

1. **کارت خلاصه در صفحه اصلی تنظیمات:**
   - نمایش زنده حجم کل فایل‌های دانلودشده + تعداد فایل‌ها + حجم کش تصاویر (مثلاً: `"۱۲ فایل دانلودشده • ۱۸.۴ مگابایت"`).
   - نوار گرافیکی افقی تفکیک‌شده به ۴ رنگ برای **تصاویر**، **پیام‌های صوتی**، **ویدیوها** و **سایر فایل‌ها**.
   - دکمه واضح **«باز کردن مدیریت فایل‌ها و دانلودها»** (باز کردن یک شیت یا صفحه کامل داخلی `DownloadsManagerDialog` / `ModalBottomSheet`).

2. **صفحه/شیت کامل «مدیریت دانلودها و فایل‌ها» (`DownloadsManagerSheet`):**
   - **بخش الف — آمار و پاکسازی هوشمند حافظه:**
     - کارت ۴گانه با حجم و تعداد فایل هر دسته (تصاویر / پیام‌های صوتی / ویدیوها / سایر فایل‌ها) + حجم کش تصاویر Coil.
     - دکمه‌های پاکسازی با دیالوگ تایید فارسی:
       - `پاکسازی کش تصاویر`
       - `پاکسازی این دسته` (بر اساس تب فعال)
       - `پاکسازی همه دانلودها`
   - **بخش ب — لیست و مدیریت فایل‌های دانلودشده:**
     - تب‌های فیلتر افقی (`FilterChip`های RTL): **همه** | **وویس** | **تصاویر** | **ویدیوها** | **فایل‌ها**
     - فیلد جستجوی سریع بر اساس نام فایل
     - نمایش هر فایل دانلودشده با آیکون دسته (یا thumbnail کوچک برای تصاویر محلی)، نام فایل، حجم (`Formatters.formatFileSize`)، تاریخ شمسی/نسبی دانلود، و دکمه‌های عملیات:
       - **باز کردن / پخش** (وویس مستقیم با `VoicePlayerManager` پخش شود؛ تصویر در پیش‌نمایش تمام‌صفحه؛ ویدیو و سایر فایل‌ها با `FileProvider`)
       - **ذخیره در گالری / Downloads گوشی** (`exportToPublicDeviceStorage` + نمایش Snackbar تایید)
       - **اشتراک‌گذاری** (`shareDownloadedFile`)
       - **حذف** (`deleteRecord` + بروزرسانی آنی لیست و نمودار حجم!)
     - حالت خالی (Empty State) تمیز فارسی وقتی هنوز فایلی دانلود نشده است.
   - **بخش ج — تنظیمات دانلود درون‌برنامه‌ای:**
     - سوییچ «دانلود خودکار تصاویر روی وای‌فای»
     - سوییچ «دانلود خودکار پیام‌های صوتی (وویس) روی وای‌فای»
     - سوییچ «اجازه دانلود خودکار روی اینترنت همراه»
     - انتخابگر سقف حجم دانلود خودکار (`۱` / `۵` / `۱۵` / `۵۰` مگابایت)
     - انتخابگر نگهداری خودکار فایل‌ها (`همیشه` / `۷ روز` / `۳۰ روز`)

---

## بخش ۸: خلاصه فایل‌های جدید و ویرایش‌شده

| نوع | مسیر فایل | نقش |
|---|---|---|
| جدید | `app/src/main/res/xml/cardinal_file_paths.xml` | مسیرهای مجاز `FileProvider` برای فایل‌های دانلودشده و کش موقت |
| جدید | `app/src/main/java/com/example/data/media/PomfUploadService.kt` | آپلودر بومی Kotlin/OkHttp برای `pomf.lain.la` (استریمی، بدون Python، با اعتبارسنجی کامل) |
| جدید | `app/src/main/java/com/example/data/media/VoiceRecorderManager.kt` | ضبط بومی وویس `.m4a` (AAC) + نمونه‌برداری زنده Waveform |
| جدید | `app/src/main/java/com/example/data/media/VoicePlayerManager.kt` | پخش‌کننده singleton وویس با کش محلی، Seek، سرعت `1x/1.5x/2x` و `AudioFocus` |
| جدید | `app/src/main/java/com/example/data/media/CardinalDownloadManager.kt` | مدیر دانلود درون‌برنامه‌ای با پیشرفت زنده، لغو، ایندکس JSON، `FileProvider` و Export به `MediaStore` |
| ویرایش | `app/build.gradle.kts` | `versionCode = 370`, `versionName = "3.7.0"` (بدون تغییر در `signingConfigs`) |
| ویرایش | `app/src/main/AndroidManifest.xml` | مجوز `RECORD_AUDIO` + ثبت `FileProvider` |
| ویرایش | `app/src/main/java/com/example/CardinalApplication.kt` | ایجاد singletonهای `pomfUploadService`, `downloadManager`, `voicePlayerManager` + اجرای سبک سیاست نگهداری فایل‌ها |
| ویرایش | `app/src/main/java/com/example/data/model/ApiModels.kt` | فیلدهای `isVoice`, `durationSec`, `waveform`, `mediaFilename`, `mediaSizeBytes` در `MediaDto` و `SendMessageRequest` |
| ویرایش | `app/src/main/java/com/example/data/local/SessionPreferences.kt` | کلیدهای تنظیمات دانلود خودکار و نگهداری فایل‌ها |
| ویرایش | `app/src/main/java/com/example/ui/viewmodel/MainViewModel.kt` | `downloadPreferencesFlow` و setterها |
| ویرایش | `app/src/main/java/com/example/ui/viewmodel/ChatViewModel.kt` | متدهای `sendUploadedMedia` و `sendVoiceMessage` |
| ویرایش | `app/src/main/java/com/example/ui/screens/ChatDetailScreen.kt` | دکمه هوشمند میکروفون↔ارسال، نوار ضبط وویس، شیت دوتبه آپلود Pomf + لینک مستقیم |
| ویرایش | `app/src/main/java/com/example/ui/components/CardinalComponents.kt` | `VoiceMessageCard` با Canvas Waveform + ارتقای `LinkMediaCard` به دانلود درون‌برنامه‌ای |
| ویرایش | `app/src/main/java/com/example/ui/screens/ProfileAndSettingsScreen.kt` | بخش کامل «مدیریت دانلودها و فایل‌ها» (آمار تفکیکی، لیست فایل‌ها، پاکسازی، تنظیمات دانلود) |
| ویرایش | `app/src/main/java/com/example/util/Formatters.kt` | نمایش `🎤 پیام صوتی` در پیش‌نمایش پیام و ریپلای |

---

## بخش ۹: چک‌لیست تست و پذیرش پیش از تحویل نهایی

پیش از پایان کار، حتماً پروژه را با `./gradlew assembleDebug` (و تست‌های واحد در صورت وجود) بیلد کنید و موارد زیر را تأیید نمایید:
1. هیچ فایل یا وابستگی Python در پروژه وجود ندارد؛ آپلود روی `pomf.lain.la` تماماً با Kotlin + OkHttp انجام می‌شود.
2. کادر پیام چت وقتی خالی است آیکون **میکروفون** نشان می‌دهد؛ به محض تایپ **حتی یک کاراکتر** آیکون فوراً به **ارسال** تبدیل می‌شود و با پاک کردن همان کاراکتر دوباره به **میکروفون** برمی‌گردد.
3. ضبط وویس روی اندروید (با درخواست مجوز `RECORD_AUDIO`) فایل `.m4a` می‌سازد، روی `pomf.lain.la` آپلود می‌کند، با `is_voice=true`، `duration_sec` و `waveform` ارسال می‌شود و هم در اندروید و هم در نسخه وب کاردینال قابل پخش است.
4. انتخاب فایل مجاز (مثلاً `.jpg`, `.mp4`, `.pdf`, `.7z`, `.mp3`) از دکمه سنجاق با نوار پیشرفت واقعی روی `pomf.lain.la` آپلود و ارسال می‌شود؛ انتخاب فایل مسدود (مثلاً `.zip`, `.docx`, `.apk`, `.exe`) پیش از آپلود با پیام فارسی روشن رد می‌شود.
5. لمس دانلود روی عکس، ویدیو، وویس یا فایل در چت، فایل را **داخل خود اپلیکیشن** (با درصد پیشرفت و قابلیت لغو) دانلود می‌کند و پس از دانلود بدون مصرف مجدد اینترنت باز/پخش می‌شود.
6. در صفحه تنظیمات، بخش **«مدیریت دانلودها و فایل‌ها»** حجم تفکیکی، لیست فایل‌های دانلودشده، دکمه‌های باز کردن/ذخیره در گالری و Downloads/اشتراک‌گذاری/حذف تکی و کلی، و تنظیمات دانلود خودکار را بدون خطا و با رابط کاربری کاملاً فارسی RTL نمایش و اجرا می‌کند.
7. به `signingConfigs` در `app/build.gradle.kts` دست نخورده و اسکرول سریع چت بدون هرگونه I/O روی Main Thread کاملاً روان است.
