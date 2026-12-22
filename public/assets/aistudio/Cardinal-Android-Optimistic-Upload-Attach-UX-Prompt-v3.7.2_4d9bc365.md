# پرامپت جامع ارتقای تجربه آپلود، ارسال آنی با حلقه پیشرفت داخل چت و بازطراحی شیت پیوست اندروید (`v3.7.2`)

> **مخاطب پرامپت:** ایجنت برنامه‌نویسی اندروید (AI Studio / Kotlin + Jetpack Compose)  
> **پروژه:** Cardinal Messenger Android (`com.aistudio.cardinal.mrxvkp` / namespace `com.example`)  
> **پایه سورس بررسی‌شده روی گیت‌هاب:** commit `0a4a0a0` (`versionCode = 370`, `versionName = "3.7.0"`) — کاملاً خودبسنده (چه روی `0a4a0a0` و چه در صورت اعمال جزئی `v3.7.1`، نتیجه نهایی را دقیقاً به استاندارد `v3.7.2` می‌رساند).

---

## ۴ اصل و خط قرمز اجباری (CRITICAL REQUIREMENTS)

1. **برندسازی ۱۰۰٪ اختصاصی کاردینال — صفر اشاره به نام سایت یا سرویس آپلود ثالث در کل UI و پیام‌های خطا:**
   - کاربر **در هیچ کجای اپلیکیشن** (نه در شیت پیوست، نه در نوار ضبط وویس، نه در وضعیت آپلود، نه در Toast/Snackbar و نه در پیام‌های خطای شبکه/پسوند/حجم) نباید نام `pomf`، `pomf.lain.la` یا عباراتی مثل «سرویس آپلود خارجی» یا «بدون ذخیره روی سرور» را ببیند.
   - کاربر باید حس کند کل زیرساخت آپلود متعلق به خود **کاردینال** است.
   - **فقط** ثابت‌های داخلی شبکه (`UPLOAD_ENDPOINT`, `BASE_URL`, `REFERER`) در لایه شبکه (`PomfUploadService.kt`) برای اتصال فنی حفظ می‌شوند و **تمام** پیام‌های قابل نمایش به کاربر باید کاملاً تمیز و اختصاصی کاردینال باشند (لیست دقیق در بخش ۲).
2. **ارسال آنی Optimistic داخل خود گفت‌وگو با حلقه پیشرفت دایره‌ای (صفر معطلی در شیت یا نوار ضبط!):**
   - وقتی کاربر عکس، ویدیو، موسیقی، فایل یا پیام صوتی (وویس) را ارسال می‌کند:
     - **شیت پیوست یا نوار ضبط وویس همان لحظه بسته می‌شود** (کاربر اصلاً معطل نمی‌ماند و می‌تواند بلافاصله پیام بعدی بنویسد یا اسکرول کند).
     - **بلافاصله یک حباب پیامِ در حال ارسال (`tempId < 0`) داخل خود گفت‌وگو نمایش داده می‌شود** که پیش‌نمایش واقعی عکس/ویدیو محلی یا کارت فایل/وویس را به همراه **حلقه پیشرفت دایره‌ای زنده (`CircularProgressIndicator`) + درصد پیشرفت + دکمه لغو (`✕`)** دقیقاً روی خود حباب پیام نشان می‌دهد.
     - در صورت لغو → آپلود متوقف و حباب حذف می‌شود. در صورت خطا → دکمه «تلاش مجدد» و «حذف» روی همان حباب نشان داده می‌شود. پس از اتمام → حباب نرم با پیام واقعی سرور جایگزین و فایل محلی در `CardinalDownloadManager` کش می‌شود.
3. **باز شدن فوری و کامل شیت پیوست (نمایش بی‌درنگ گزینه‌های پایین از اولین فریم — بدون نیاز به اسکرول یا کشیدن شیت!):**
   - هنگام لمس آیکون سنجاق، `ModalBottomSheet` باید با `skipPartiallyExpanded = true` و ارتفاع ثابت هوشمند (`~64%` ارتفاع صفحه) باز شود و **نوار تب‌های پایین شیت (`گالری | فایل | موسیقی | نظرسنجی | مخاطب | ارسال با لینک`) از لحظه اول باز شدن شیت کاملاً قفل‌شده در پایین (Pinned) و بدون حتی یک میلی‌متر اسکرول یا کشیدن شیت در معرض دید باشد!**
4. **حفظ کامل امضا و امکانات فعلی:**
   - به `signingConfigs` و `buildTypes` در `app/build.gradle.kts` دست **نزنید** (فقط `versionCode = 372`, `versionName = "3.7.2"`).
   - **هیچ Pythonی** وارد پروژه نکنید؛ آپلود همچنان ۱۰۰٪ بومی با Kotlin + OkHttp است.
   - تمام امکانات `v3.7.0` (ضبط/پخش وویس، دانلود درون‌برنامه‌ای `CardinalDownloadManager`، بخش مدیریت دانلودها در تنظیمات `DownloadsManagerComponents.kt`، دکمه هوشمند میکروفون↔ارسال، و Fast-Scroll) کاملاً حفظ شوند.

---

## بخش ۱: نسخه و مجوزهای مانیفست

### ۱.۱. فایل `app/build.gradle.kts`
تنها نسخه را در `defaultConfig` آپدیت کنید (دست به `signingConfigs` نزنید):
```kotlin
versionCode = 372
versionName = "3.7.2"
```

### ۱.۲. فایل `app/src/main/AndroidManifest.xml`
اطمینان حاصل کنید این مجوزها در مانیفست ثبت شده‌اند (در کنار `RECORD_AUDIO` و `FileProvider` موجود):
```xml
<uses-permission android:name="android.permission.READ_MEDIA_IMAGES" />
<uses-permission android:name="android.permission.READ_MEDIA_VIDEO" />
<uses-permission android:name="android.permission.READ_MEDIA_AUDIO" />
<uses-permission android:name="android.permission.READ_MEDIA_VISUAL_USER_SELECTED" />
<uses-permission
    android:name="android.permission.READ_EXTERNAL_STORAGE"
    android:maxSdkVersion="32" />
<uses-permission android:name="android.permission.CAMERA" />
<uses-feature
    android:name="android.hardware.camera"
    android:required="false" />
```

---

## بخش ۲: پاکسازی ۱۰۰٪ نام سرویس آپلود ثالث از کل اپلیکیشن (White-Label برند کاردینال)

تمام فایل‌های زیر را بررسی و تک‌تک متن‌های قابل‌مشاهده برای کاربر را به برند اختصاصی کاردینال تبدیل کنید:

### ۲.۱. در `app/src/main/java/com/example/data/media/PomfUploadService.kt`
ثابت‌های داخلی `UPLOAD_ENDPOINT`, `BASE_URL`, `REFERER` دست‌نخورده بمانند، اما **همه پیام‌های فارسی** را دقیقاً به این شکل تمیز کنید:
- خطای اتصال شبکه: `"خطا در اتصال هنگام ارسال فایل. لطفاً اتصال اینترنت را بررسی کنید و دوباره تلاش کنید."`
- خطای `429`: `"تعداد ارسال‌های پیاپی زیاد بود؛ لطفاً چند لحظه صبر کنید و دوباره امتحان کنید."`
- خطای `403`: `"ارسال این فایل در حال حاضر مجاز نیست."`
- خطای پاسخ نامعتبر / `!success`: `"فرمت یا محتوای این فایل قابل ارسال نیست."`
- خطای حجم بالای ۱ گیگابایت: `"حجم فایل ($formatted) بیشتر از حد مجاز (۱ گیگابایت) است."`
- خطای بدون پسوند: `"فایل انتخاب‌شده پسوند ندارد؛ لطفاً فایلی با پسوند معتبر انتخاب کنید."`
- خطای پسوند مسدود (`BLOCKED_EXTENSIONS`): `"پسوند .$ext پشتیبانی نمی‌شود. برای اسناد یا فایل‌های فشرده می‌توانید از .pdf یا .7z استفاده کنید."`
- هشدار پسوند ناشناخته: `"پسوند .$ext ممکن است پشتیبانی نشود."`

### ۲.۲. در `VoiceAndMediaComponents.kt` و `ChatDetailScreen.kt` و شیت پیوست جدید
- هیچ عبارتی مثل `"آپلود فایل (Pomf)"`، `"روی Pomf"`، `"pomf.lain.la"`، `"بدون ذخیره دائمی روی سرور"` یا `"سیاست لینک‌محور کاردینال"` در هیچ متن، دکمه، عنوان، زیرعنوان یا Toastای وجود نداشته باشد!
- در `VoiceRecordingComposerBar`: هیچ متنی با نام Pomf نباشد (اصلاً نوار ضبط پس از لمس ارسال فوراً بسته می‌شود و پیشرفت داخل خود حباب وویس در چت نشان داده می‌شود!).

---

## بخش ۳: ارسال آنی Optimistic داخل گفت‌وگو با حلقه پیشرفت دایره‌ای (برای عکس، ویدیو، موسیقی، فایل و وویس)

`ChatViewModel.kt` همین الآن معماری `pendingIdCounter = AtomicLong(-1L)` و `pendingMessagesFlow = MutableStateFlow<List<MessageDto>>(emptyList())` را دارد! دقیقاً از همین معماری موجود برای ارسال آنی مدیا استفاده کنید:

### ۳.۱. مدل وضعیت آپلود زنده (در `ChatViewModel.kt` یا فایل جدید `PendingMediaUpload.kt`)
```kotlin
data class PendingMediaUploadState(
  val tempMessageId: Long,
  val chatId: Long,
  val progress: Float = 0.02f,       // 0f..1f
  val isFailed: Boolean = false,
  val errorMessage: String? = null,
  val localUri: Uri? = null,
  val localFile: File? = null,
  val filename: String,
  val sizeBytes: Long,
  val caption: String? = null,
  val isVoice: Boolean = false,
  val durationSec: Int? = null,
  val waveform: List<Int>? = null,
)
```

### ۳.۲. متدهای جدید در `app/src/main/java/com/example/ui/viewmodel/ChatViewModel.kt`
- یک `StateFlow<Map<Long, PendingMediaUploadState>>` به نام `pendingMediaUploadsFlow` و یک `ConcurrentHashMap<Long, Job>` به نام `uploadJobs` تعریف کنید.
- متدهای زیر را پیاده کنید:
  1. **`enqueueMediaUpload(context: Context, uri: Uri, caption: String?)`**:
     - با `app.pomfUploadService.inspectUri(context, uri)` نام، حجم، پسوند و `messageType` را سریع بخواند.
     - اگر `validation is PomfValidationResult.Rejected`: پیام خطای فارسی را در `_uiState` (Snackbar/errorMessage) نمایش دهد و بازگردد.
     - بلافاصله یک `tempId = pendingIdCounter.getAndDecrement()` بسازد.
     - یک `MessageDto` موقت بسازد (`id = tempId`, `chatId = currentChatId`, `messageType = info.messageType`, `body = caption`, `isMine = true`, `localSendState = "sending"`, `media = MediaDto(url = uri.toString(), type = mediaKindFromMessageType(info.messageType), format = info.extension, filename = info.displayName, sizeBytes = info.sizeBytes, blurByDefault = false)`).
     - همان میلی‌ثانیه به `pendingMessagesFlow` و `pendingMediaUploadsFlow` اضافه کند و `replyTo` را پاک کند.
     - سپس در یک `Job` پس‌زمینه (`viewModelScope.launch(Dispatchers.IO)`):
       - `app.pomfUploadService.uploadUri(context, uri, isVoice = false, onProgress = { p -> updateUploadProgress(tempId, p) })` (با throttle هر ~60ms برای جلوگیری از recomposition بیش‌ازحد!).
       - پس از موفقیت آپلود → `repo.sendMessage(targetId, SendMessageRequest(messageType = res.messageType, mediaUrl = res.url, mediaFilename = res.filename, mediaSizeBytes = res.sizeBytes, body = caption, replyToId = replyTargetId, isSilent = isSilent, clientMsgId = clientMsgId))`.
       - پس از ثبت موفق در سرور:
         - کپی سبک یا ثبت فایل محلی در `app.downloadManager` تا خود فرستنده دیگر مجبور به دانلود آن نشود!
         - حذف `tempId` از `pendingMessagesFlow` و `pendingMediaUploadsFlow` و اضافه شدن پیام واقعی سرور به کش و لیست چت!
       - در صورت لغو (`CancellationException`) → حذف کامل `tempId` از `pendingMessagesFlow` و `pendingMediaUploadsFlow`.
       - در صورت خطا → به‌روزرسانی `pendingMediaUploadsFlow[tempId]` با `isFailed = true, errorMessage = err` و `localSendState = "failed"` روی حباب موقت تا کاربر بتواند «تلاش مجدد» یا «حذف» را بزند!
  2. **`enqueueMultipleMediaUploads(context: Context, uris: List<Uri>, caption: String?)`**:
     - برای انتخاب چندتایی از گالری: تمام آیتم‌های انتخاب‌شده **همان لحظه** به صورت Optimistic وارد چت شوند (کپشن فقط روی اولین آیتم اعمال شود) و در پس‌زمینه به‌ترتیب (یا با همزمانی حداکثر ۲ فایل) با حلقه پیشرفت روی هر حباب آپلود و ارسال شوند!
  3. **`enqueueVoiceUpload(context: Context, recordedVoice: RecordedVoiceFile)`**:
     - به محض لمس دکمه ارسال در نوار ضبط وویس، **نوار ضبط فوری بسته می‌شود** و یک حباب وویس موقت (`isVoice = true`, `durationSec`, `waveform`, `url = Uri.fromFile(recordedVoice.file).toString()`) همان لحظه داخل چت با **حلقه پیشرفت دایره‌ای** ظاهر می‌شود!
     - در پس‌زمینه با `app.pomfUploadService.uploadFile(recordedVoice.file, ...)` آپلود و با `SendMessageRequest(messageType = "voice_link", isVoice = true, durationSec = ..., waveform = ...)` ارسال می‌شود؛ سپس فایل محلی در `app.downloadManager.registerPreDownloadedFile(...)` ثبت و حباب با پیام واقعی سرور جایگزین می‌شود!
  4. **`cancelMediaUpload(tempMessageId: Long)`**: `uploadJobs.remove(tempMessageId)?.cancel()` + حذف حباب موقت از چت.
  5. **`retryMediaUpload(context: Context, tempMessageId: Long)`**: راه‌اندازی مجدد آپلود برای همان `PendingMediaUploadState` شکست‌خورده.
  6. **`discardMediaUpload(tempMessageId: Long)`**: حذف حباب شکست‌خورده و پاک کردن فایل موقت وویس (اگر بود).

### ۳.۳. نمایش حلقه پیشرفت دایره‌ای روی خود حباب پیام در `ChatDetailScreen.kt` و `CardinalComponents.kt`
- در `ChatDetailScreen.kt`: `val pendingUploads by viewModel.pendingMediaUploadsFlow.collectAsStateWithLifecycle()` را بخوانید و برای هر پیام که `pendingUploads[message.id]` دارد، آن را به `LinkMediaCard` (یا یک کامپوزابل اختصاصی `UploadingMediaBubbleCard`) پاس دهید:
  - **حالت عکس و ویدیو در حال آپلود (`image` / `video`):**
    - نمایش واقعی پیش‌نمایش عکس/ویدیوی محلی (`AsyncImage` با `data = uploadState.localUri ?: uploadState.localFile`) در کادر گرد `RoundedCornerShape(14.dp)` با ارتفاع حداکثر `240.dp` + یک overlay تیره ملایم (`Color.Black.copy(alpha = 0.34f)`).
    - دقیقاً در مرکز تصویر: یک دایره شیشه‌ای تیره (`56.dp`, `Color(0xB80F172A)`) شامل:
      - `CircularProgressIndicator(progress = { uploadState.progress.coerceIn(0.03f, 1f) }, color = Color.White, trackColor = Color.White.copy(alpha = 0.24f), strokeWidth = 3.dp, modifier = Modifier.size(48.dp))`
      - وسط حلقه: آیکون سفید `Icons.Rounded.Close` (`22.dp`) که لمس آن `onCancelUpload(message.id)` را اجرا می‌کند!
    - دقیقاً زیر دایره: یک کپسول تیره کوچک با درصد فارسی زنده (مثلاً `۴۸٪` یا هنگام `progress >= 0.99f` عبارت `در حال ثبت...`).
    - اگر `uploadState.isFailed == true`: نمایش دکمه دایره‌ای `Icons.Rounded.Refresh` وسط عکس + نوار خطای کوتاه با دکمه‌های «تلاش مجدد» و «حذف».
  - **حالت فایل، موسیقی و پیام صوتی (وویس) در حال آپلود:**
    - دقیقاً با همان ظاهر کارت فایل یا `VoiceMessageCard` داخل حباب پیام، اما دکمه دایره‌ای `44.dp` سمت راست حباب تبدیل به **حلقه پیشرفت دایره‌ای (`CircularProgressIndicator`) + آیکون `✕` در مرکز برای لغو** می‌شود!
    - در زیر نام فایل / موج وویس: نمایش زنده `"در حال ارسال... ۴۸٪ • ۳.۲ مگابایت"` (بدون نام هیچ سایت دیگری!).
    - در صورت خطا: دکمه `Icons.Rounded.Refresh` + «تلاش مجدد» و «حذف».

---

## بخش ۴: بازطراحی حرفه‌ای شیت پیوست (`TelegramAttachSheet.kt`) + رفع تضمینی مشکل باز شدن ناقص نوار پایین

### ۴.۱. علت باگ قبلی و راه‌حل ۱۰۰٪ تضمینی نمایش فوری نوار تب‌های پایین
در Material 3 Compose، اگر `ModalBottomSheet` با `skipPartiallyExpanded = false` باز شود و ارتفاع محتوای شیت از ۵۰٪ صفحه بیشتر باشد، سیستم در حالت اولیه نیمه‌باز (~۵۰٪) باز می‌شود و **نوار تب‌های پایین شیت بیرون از صفحه قرار می‌گیرد** و کاربر مجبور می‌شود شیت را بالا بکشد/اسکرول کند!

**راه‌حل اجباری و بدون خطا:**
1. **`val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)`** — این باعث می‌شود شیت به محض کلیک روی آیکون سنجاق یک‌جا به ارتفاع کاملِ طراحی‌شده خودش باز شود!
2. **ارتفاع هوشمند متناسب با صفحه گوشی (نه تمام‌صفحه که حس چت از بین برود، نه نصفه که گزینه‌ها مخفی شوند):**
   ```kotlin
   val config = LocalConfiguration.current
   val sheetHeight = (config.screenHeightDp * 0.62f).dp.coerceIn(390.dp, 540.dp)
   ```
3. **چیدمان قفل‌شده (`Pinned Bottom Bar`) — نوار تب‌های پایین همیشه در معرض دید از میلی‌ثانیه اول:**
   ```kotlin
   ModalBottomSheet(
     onDismissRequest = onDismiss,
     sheetState = sheetState,
     shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
     containerColor = if (extColors.isDark) Color(0xFF171E29) else Color(0xFFFFFFFF),
     dragHandle = {
       Box(
         modifier = Modifier.padding(top = 10.dp, bottom = 6.dp)
           .size(width = 38.dp, height = 4.dp)
           .clip(CircleShape)
           .background(extColors.textDim.copy(alpha = 0.4f))
       )
     },
   ) {
     Column(
       modifier = Modifier
         .fillMaxWidth()
         .height(sheetHeight)
         .navigationBarsPadding(),
     ) {
       // 1) بخش بالای قابل اسکرول (گرید گالری / فایل / موسیقی / مخاطب / ارسال با لینک)
       Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
         // محتوای تب فعال اینجا رندر می‌شود
       }

       HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)

       // 2) بخش پایینی قفل‌شده (از همان فریم اول ۱۰۰٪ قابل مشاهده و لمس — بدون نیاز به اسکرول!)
       if (selectedGalleryItems.isNotEmpty() && activeTab == AttachTab.GALLERY) {
         GallerySendSelectionBar(...)
       } else {
         TelegramAttachBottomBar(...)
       }
     }
   }
   ```
   > **نتیجه قطعی:** با این چیدمان، به محض لمس دکمه سنجاق، شیت در ~۶۲٪ ارتفاع صفحه باز می‌شود، بالای چت همچنان به‌زیبایی پشت شیت پیداست (دقیقاً مشابه تلگرام)، گرید ۳ ستونه گالری + کاشی دوربین در بخش بالایی قرار می‌گیرد و **نوار افقی گزینه‌های پایین (`گالری | فایل | موسیقی | نظرسنجی | مخاطب | ارسال با لینک`) بلافاصله از همان لحظه اول در پایین صفحه کاملاً نمایان و قابل لمس است!**

### ۴.۲. ارتقای دیزاین بصری شیت پیوست (سطح تلگرام مدرن)
1. **نوار تب‌های افقی پایین (`TelegramAttachBottomBar`):**
   - پس‌زمینه تمیز (`if (extColors.isDark) Color(0xFF141A24) else Color(0xFFF8FAFC)`) با `height(72.dp)` و `Row` با `horizontalScroll(rememberScrollState())` + `horizontalArrangement = Arrangement.spacedBy(6.dp)` و `padding(horizontal = 10.dp)`.
   - ترتیب تب‌ها از راست به چپ (RTL):
     1. **گالری** (`Icons.Rounded.PhotoLibrary`, رنگ تم `Color(0xFF2AABEE)`) — تب پیش‌فرض
     2. **فایل** (`Icons.Rounded.InsertDriveFile`, رنگ تم `Color(0xFF38BDF8)`)
     3. **موسیقی** (`Icons.Rounded.MusicNote`, رنگ تم `Color(0xFFF97316)`)
     4. **نظرسنجی** (`Icons.Rounded.BarChart`, رنگ تم `Color(0xFFF59E0B)`) — *فقط در گروه‌ها و کانال‌ها* (لمس آن شیت را بسته و دیالوگ نظرسنجی را باز می‌کند)
     5. **مخاطب** (`Icons.Rounded.Person`, رنگ تم `Color(0xFF22C55E)`)
     6. **ارسال با لینک** (`Icons.Rounded.Link`, رنگ تم `Color(0xFF8B5CF6)`) — **آخرین گزینه در نوار پایین** (چون ارسال با لینک دیگر ملاک اصلی نیست)
   - **ظاهر شیک هر آیتم تب:**
     - تب **فعال**: داخل یک کپسول گرد شیک (`RoundedCornerShape(22.dp)`, `background = tabColor.copy(alpha = if (extColors.isDark) 0.22f else 0.14f)`, `padding(horizontal = 14.dp, vertical = 7.dp)`) با آیکون پررنگ `22.dp` و متن واضح `11.5.sp` با `FontWeight.Bold`!
     - تب **غیرفعال**: آیکون تمیز `22.dp` داخل دایره نرم کم‌رنگ یا شفاف با متن `11.sp` با رنگ `extColors.textSecondary`.
2. **دیزاین تب «گالری» (گرید ۳ ستونه شیک + کاشی دوربین + انتخاب چندتایی):**
   - `LazyVerticalGrid(columns = GridCells.Fixed(3), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp))`
   - گوشه‌های هر کاشی `RoundedCornerShape(8.dp)` برای ظاهر مدرن و تمیز!
   - **کاشی اول (`camera_tile`):** پس‌زمینه گرادیان تیره شیک (`Color(0xFF263040)` تا `Color(0xFF1A222E)` در تم تیره و `Color(0xFFE2E8F0)` در تم روشن)، آیکون بزرگ `Icons.Rounded.CameraAlt` (`32.dp`) و برچسب کوچک «دوربین». با لمس آن دوربین باز می‌شود و عکس گرفته‌شده فوری با `onEnqueueUploads(...)` وارد چت شده و شیت بسته می‌شود!
   - **کاشی‌های گالری:** پیش‌نمایش سریع با Coil (`size(280)`، صفر لگ)، بج کوچک مدت زمان برای ویدیوها (`0:15` در کپسول مشکی نیمه‌شفاف)، و **دایره انتخاب (`24.dp`) در گوشه بالا-چپ** با حاشیه سفید `1.8.dp` که هنگام انتخاب آبی (`extColors.accent`) و شماره‌دار (`۱`، `۲`، ... حداکثر ۵ مورد) می‌شود و کاشی کمی به داخل (`scale = 0.94f`) انیمیشن نرم می‌خورد!
   - **نوار ارسال هنگام انتخاب در گالری (`GallerySendSelectionBar`):**
     - کادر متن قرصی «افزودن کپشن...» + دکمه دایره‌ای آبی ارسال با بج شمارنده (مثلاً `۳`)!
     - به محض لمس دکمه ارسال → **شیت همان لحظه بسته می‌شود (`onDismiss()`)** و تمام عکس‌ها/ویدیوهای انتخاب‌شده با `viewModel.enqueueMultipleMediaUploads(...)` بلافاصله با **حلقه پیشرفت دایره‌ای** داخل خود گفت‌وگو ظاهر و آپلود می‌شوند!
   - در صورت نداشتن مجوز گالری: کارت شیک و جمع‌وجور درخواست دسترسی به گالری + دکمه جایگزین «انتخاب از گالری سیستمی (`PickMultipleVisualMedia(5)`)» + دکمه دوربین.
3. **دیزاین تب «فایل»:**
   - کارت دکمه مدرن با آیکون پوشه آبی: **«انتخاب فایل از حافظه گوشی»** (`OpenDocument`) — به محض انتخاب یک فایل معتبر، یا مستقیماً کارت پیش‌نمایش + کپشن + دکمه «ارسال» نمایش داده شود (که با زدن «ارسال»، شیت فوری بسته و فایل با حلقه پیشرفت داخل چت آپلود شود!).
   - زیر آن: بخش **«فایل‌های دانلودشده اخیر»** از `downloadManager.recordsFlow.take(8)` با آیکون رنگی هر دسته، نام فایل و حجم برای ارسال مجدد سریع!
   - یک خط راهنمای کوتاه بدون نام هیچ سایت خارجی: `"حداکثر حجم ۱ گیگابایت • فرمت‌های مجاز: عکس، ویدیو، صوت، PDF، 7z و اسناد"`.
4. **دیزاین تب «موسیقی»:**
   - لیست فایل‌های صوتی گوشی از `DeviceMediaLoader.loadAudioFiles(context)` با آیکون دایره‌ای نارنجی موسیقی، نام آهنگ، خواننده، مدت زمان و حجم + دکمه «انتخاب فایل صوتی از پوشه‌ها» در بالا؛ با لمس هر ترک و زدن ارسال، شیت فوری بسته و فایل با حلقه پیشرفت داخل چت ارسال می‌شود!
5. **دیزاین تب «مخاطب»:**
   - فیلد جستجوی سریع + لیست مخاطبین با آواتار رنگی و نام؛ لمس هر مخاطب مستقیم کارت مخاطب را ارسال و شیت را می‌بندد.
6. **دیزاین تب «ارسال با لینک» (گزینه آخر نوار پایین):**
   - فرم تمیز ورود لینک مستقیم (`https://...`), چیپ‌های انتخاب نوع (`خودکار | تصویر | ویدیو | فایل`), کپشن (با دکمه اسپویلر `||...||`) و دکمه «ارسال لینک».

---

## بخش ۵: ارتقای دیزاین کادر پیام پایین در `ChatDetailScreen.kt`

در `app/src/main/java/com/example/ui/screens/ChatDetailScreen.kt`:
1. **دکمه دایره‌ای سمت راست (`chat_send_button`):** در هر دو حالت میکروفون (`draftTextSnapshot.isEmpty()`) و ارسال (`draftTextSnapshot.isNotEmpty()`) دارای پس‌زمینه آبی/اکسنت پررنگ (`sendFabColor`) و آیکون **سفید (`Color.White`)** با انیمیشن نرم `AnimatedContent` باشد (دقیقاً مشابه ظاهر تلگرام مدرن).
2. **آیکون سنجاق (`chat_attach_button`):** به داخل سمت راست قرص کادر متن (`RoundedCornerShape(24.dp)`) منتقل شود (کنار دکمه میکروفون/ارسال)، تا ساختار کادر پیام یکدست، مدرن و جادار شود:
   `[ دکمه دایره‌ای آبی میکروفون/ارسال ]`  `[ ( 📎 سنجاق )  پیام...  ( 😊 ایموجی ) ]`
3. **حذف کامل منوی میانی قدیمی `showAttachSheet` («سیاست لینک‌محور»):** لمس آیکون سنجاق مستقیماً `TelegramStyleAttachSheet` را باز کند.
4. **اتصال ضبط وویس به ارسال Optimistic داخل چت:** وقتی کاربر در `VoiceRecordingComposerBar` دکمه ارسال وویس را زد:
   - دیگر داخل نوار ضبط منتظر آپلود نماند (`isUploadingVoice` در نوار ضبط حذف شود)!
   - `voiceRecorder.stopAndCollect()` اجرا شود، نوار ضبط فوراً بسته و کادر تایپ آزاد شود، و `viewModel.enqueueVoiceUpload(context, result.voice)` صدا زده شود تا وویس همان لحظه با **حلقه پیشرفت دایره‌ای** داخل خود گفت‌وگو ظاهر و آپلود شود!
5. گزینه «ارسال پیام اسپویلر (متن مخفی)» در منوی `DropdownMenu` روی نگه‌داشتن دکمه ارسال حفظ شود.

---

## بخش ۶: فایل جدید `DeviceMediaLoader.kt` و خلاصه فایل‌های پروژه

| نوع | مسیر فایل | تغییرات |
|---|---|---|
| جدید | `app/src/main/java/com/example/data/media/DeviceMediaLoader.kt` | لودر سریع و غیرمسدودکننده عکس/ویدیو و موسیقی گوشی از `MediaStore` + helperهای مجوز |
| جدید | `app/src/main/java/com/example/ui/components/TelegramAttachSheet.kt` | شیت پیوست مدرن با `skipPartiallyExpanded = true`، نوار تب‌های قفل‌شده پایین (`گالری \| فایل \| موسیقی \| نظرسنجی \| مخاطب \| ارسال با لینک`)، گرید ۳ ستونه + کاشی دوربین |
| ویرایش | `app/build.gradle.kts` | `versionCode = 372`, `versionName = "3.7.2"` (دست نزدن به `signingConfigs`) |
| ویرایش | `app/src/main/AndroidManifest.xml` | مجوزهای `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `READ_MEDIA_AUDIO`, `READ_MEDIA_VISUAL_USER_SELECTED`, `READ_EXTERNAL_STORAGE (maxSdk 32)`, `CAMERA` |
| ویرایش | `app/src/main/java/com/example/data/media/PomfUploadService.kt` | حذف کامل نام `pomf` / `pomf.lain.la` از تمام پیام‌های فارسی خطا و اعتبارسنجی |
| ویرایش | `app/src/main/java/com/example/ui/viewmodel/ChatViewModel.kt` | افزودن `pendingMediaUploadsFlow` و متدهای `enqueueMediaUpload`, `enqueueMultipleMediaUploads`, `enqueueVoiceUpload`, `cancelMediaUpload`, `retryMediaUpload`, `discardMediaUpload` |
| ویرایش | `app/src/main/java/com/example/ui/components/CardinalComponents.kt` | نمایش `UploadingMediaBubbleCard` (پیش‌نمایش عکس/ویدیو محلی یا کارت فایل/وویس با **حلقه پیشرفت دایره‌ای + درصد + دکمه لغو ✕ / تلاش مجدد**) برای پیام‌های در حال ارسال |
| ویرایش | `app/src/main/java/com/example/ui/components/VoiceAndMediaComponents.kt` | پاکسازی تمام متن‌های `Pomf` و حذف `PomfUploadAndLinkSheet` قدیمی (حفظ `VoiceMessageCard` و `VoiceRecordingComposerBar`) |
| ویرایش | `app/src/main/java/com/example/ui/screens/ChatDetailScreen.kt` | انتقال سنجاق به داخل قرص متن، آبی/سفید کردن دکمه میکروفون/ارسال، حذف منوی قدیمی، اتصال مستقیم به `TelegramStyleAttachSheet` و ارسال Optimistic آنی داخل چت برای مدیا و وویس |

---

## بخش ۷: چک‌لیست تست و پذیرش پیش از تحویل

پیش از پایان کار، پروژه را با `./gradlew assembleDebug` بیلد کنید و موارد زیر را تک‌تک تأیید نمایید:
1. جستجو برای رشته `pomf` در تمام متن‌های قابل‌مشاهده UI و پیام‌های خطای فارسی (در `PomfUploadService.kt`, `VoiceAndMediaComponents.kt`, `TelegramAttachSheet.kt`, `ChatDetailScreen.kt`) **صفر نتیجه** برگرداند (کاربر هیچ‌جا نام سرویس خارجی نبیند).
2. با یک بار لمس آیکون سنجاق، شیت پیوست به صورت کامل و شیک باز می‌شود و **نوار گزینه‌های پایین (`گالری | فایل | موسیقی | نظرسنجی | مخاطب | ارسال با لینک`) بلافاصله از همان لحظه اول بدون هیچ اسکرول یا کشیدن شیت به بالا کاملاً دیده می‌شود و قابل لمس است**.
3. با انتخاب عکس، ویدیو، موسیقی، فایل یا ضبط وویس و لمس «ارسال»، شیت/نوار ضبط **فوراً بسته می‌شود** و پیام بلافاصله داخل خود گفت‌وگو با **حلقه پیشرفت دایره‌ای زنده + درصد + دکمه لغو `✕`** نمایش داده می‌شود و پس از اتمام نرم با پیام نهایی جایگزین می‌گردد.
4. دیزاین کادر پیام (سنجاق داخل قرص متن، دکمه دایره‌ای آبی/سفید میکروفون↔ارسال) و دیزاین شیت پیوست (کاشی دوربین، دایره‌های انتخاب شماره‌دار، تب‌های رنگی شیک) در هر دو تم روشن و تیره و با RTL فارسی کاملاً تمیز و حرفه‌ای است.
5. به `signingConfigs` در `app/build.gradle.kts` دست نخورده و هیچ Pythonی در پروژه نیست.
