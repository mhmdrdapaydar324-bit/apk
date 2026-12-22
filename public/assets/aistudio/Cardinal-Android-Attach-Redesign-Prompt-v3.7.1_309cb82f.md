# پرامپت بازطراحی مدرن بخش آپلود و پیوست + کادر پیام کاردینال اندروید (`v3.7.1`)

> **مخاطب پرامپت:** ایجنت برنامه‌نویسی اندروید (AI Studio / Kotlin + Jetpack Compose)  
> **پروژه:** Cardinal Messenger Android (`com.aistudio.cardinal.mrxvkp` / namespace `com.example`)  
> **پایه سورس بررسی‌شده روی گیت‌هاب:** commit `0a4a0a0` (`versionCode = 370`, `versionName = "3.7.0"`)  
> **هدف این نسخه (`v3.7.1`):** بازطراحی کامل UX/UI بخش پیوست و آپلود فایل (دقیقاً به سبک شیت گالری کشویی تلگرام با نوار تب‌های افقی پایین شامل **گالری، فایل، موسیقی، نظرسنجی، مخاطب و گزینه فرعی ارسال با لینک**)، حذف لایه میانی قدیمی «سیاست لینک‌محور کاردینال»، و یکپارچه‌سازی ظاهر کادر پیام پایین.

---

## قوانین و خطوط قرمز اجباری (CRITICAL CONSTRAINTS)

1. **ممنوعیت کامل Python:** آپلود فایل‌ها همچنان **۱۰۰٪ بومی با Kotlin + OkHttp** از طریق `PomfUploadService.kt` موجود انجام شود (بدون هیچ تغییر به سمت Python یا کتابخانه خارجی).
2. **دست نزدن به امضا و بیلد:** بخش `signingConfigs` و `buildTypes` در `app/build.gradle.kts` را به هیچ عنوان تغییر **ندهید** (تنها `versionCode = 371` و `versionName = "3.7.1"` را به‌روزرسانی کنید).
3. **حفظ کامل امکانات `v3.7.0`:** کلاس‌های `PomfUploadService.kt`، `CardinalDownloadManager.kt`، `VoiceRecorderManager.kt`، `VoicePlayerManager.kt`، `VoiceMessageCard`، `VoiceRecordingComposerBar`، بخش «مدیریت دانلودها و فایل‌ها» در تنظیمات (`DownloadsManagerComponents.kt`)، رفتار دکمه هوشمند میکروفون↔ارسال، و بهینه‌سازی‌های Fast-Scroll کاملاً حفظ شوند.
4. **حذف کامل پیام و منوی قدیمی «لینک‌محور»:** در `ChatDetailScreen.kt` (خطوط ~۲۵۷۲–۲۶۶۸)، منوی میانی قدیمی `showAttachSheet` که متن «ارسال لینک تصویر / ویدیو / فایل — سیاست لینک‌محور کاردینال (بدون آپلود مستقیم)» داشت باید **کاملاً حذف** شود و لمس آیکون سنجاق مستقیماً شیت جدید `TelegramStyleAttachSheet` را باز کند.
5. **جایگاه «ارسال با لینک»:** از آنجایی که دیگر ارسال با لینک ملاک اصلی آپلود نیست، گزینه **«لینک» (ارسال با لینک)** به عنوان **آخرین تب در نوار افقی پایین شیت پیوست** قرار بگیرد (نه صفحه اول و نه متن اصلی!).
6. **تم روشن و تیره + RTL فارسی:** تمام اجزای جدید کاملاً راست‌چین، فارسی و هماهنگ با `LocalCardinalColors.current` باشند.

---

## بخش ۱: مجوزهای گالری و دوربین در مانیفست + نسخه

### ۱.۱. فایل `app/build.gradle.kts`
- فقط در `defaultConfig` (بدون دست زدن به `signingConfigs`):
  ```kotlin
  versionCode = 371
  versionName = "3.7.1"
  ```

### ۱.۲. فایل `app/src/main/AndroidManifest.xml`
مجوزهای استاندارد خواندن رسانه برای نمایش گرید واقعی گالری و لیست موسیقی (سازگار با اندروید ۷ تا ۱۵، بدون اجبار به داشتن دوربین روی تبلت‌ها) را اضافه کنید:
```xml
<!-- Gallery & Audio picker for Telegram-style attach sheet -->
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
> `FileProvider` با `${applicationId}.fileprovider` و `res/xml/cardinal_file_paths.xml` (شامل `cache-path` به نام `cardinal_temp`) از نسخه `v3.7.0` در مانیفست موجود است و برای ذخیره عکس موقت دوربین (`TakePicture`) مستقیم قابل استفاده است.

---

## بخش ۲: اصلاح ظاهر کادر پیام پایین در `ChatDetailScreen.kt` (سبک تلگرام مدرن)

در `app/src/main/java/com/example/ui/screens/ChatDetailScreen.kt` (حوالی خطوط ۵۳۱۰ تا ۵۶۴۰):

1. **ظاهر دکمه دایره‌ای میکروفون / ارسال (`chat_send_button` در سمت راست RTL):**
   - رنگ پس‌زمینه دکمه در **هر دو حالت میکروفون و ارسال** (وقتی `waitSec == 0`) آبی/اکسنت پررنگ `sendFabColor` (با گرادیان نرم یا `sendFabColor`) و رنگ آیکون آن **سفید (`Color.White`)** باشد (دقیقاً مشابه ظاهر تلگرام مدرن — برجسته، خوانا و تمیز).
   - رفتار دقیق همچنان حفظ شود:
     - وقتی `draftTextSnapshot.isEmpty() && !isEditing && waitSec == 0` → نمایش آیکون `Icons.Rounded.Mic` و ضبط وویس با لمس.
     - به محض تایپ **حتی یک کاراکتر کوچک** (`draftTextSnapshot.isNotEmpty()`) → تغییر فوری و نرم با `AnimatedContent` به آیکون `Icons.AutoMirrored.Rounded.Send`.
2. **انتقال آیکون سنجاق (`chat_attach_button`) به داخل قرص کادر متن (`Surface` با `RoundedCornerShape(24.dp)`):**
   - آیکون سنجاق جداگانه بیرون قرص حذف شود و دقیقاً داخل سمت راست (`Start` در RTL) قرص کادر متن قرار گیرد (کنار دکمه میکروفون/ارسال)، تا ساختار ردیف پایین دقیقاً این‌گونه باشد (از راست به چپ در RTL):
     `[ دکمه دایره‌ای آبی میکروفون/ارسال (44.dp) ]`  `[ ( 📎 سنجاق )  متن «پیام...»  ( 😊 ایموجی ) ]`
   - وقتی `isEditing == true` باشد، آیکون سنجاق داخل قرص مخفی شود.
   - `testTag("chat_attach_button")` روی دکمه سنجاق حفظ شود.
3. **حفظ دسترسی به گزینه‌های ویژه متنی در منوی نگه‌داشتن دکمه ارسال (`DropdownMenu` روی `chat_send_button`):**
   - علاوه بر «ارسال بی‌صدا» و «ارسال زمان‌بندی‌شده»، یک آیتم «ارسال پیام اسپویلر (متن مخفی)» نیز در همین `DropdownMenu` (و در تب لینک/متن) در دسترس باشد تا با حذف منوی میانی قدیمی، قابلیت `SendSpoilerMessageDialog` از بین نرود.

---

## بخش ۳: لودر سبک رسانه‌های گوشی (`DeviceMediaLoader.kt`)

### فایل جدید: `app/src/main/java/com/example/data/media/DeviceMediaLoader.kt`

یک کلاس سبک و کاملاً غیرمسدودکننده (`Dispatchers.IO`) برای خواندن سریع گالری و موسیقی‌های گوشی از `MediaStore`:

```kotlin
data class DeviceVisualMediaItem(
  val id: Long,
  val uri: Uri,
  val displayName: String,
  val mimeType: String,
  val sizeBytes: Long,
  val dateAddedSec: Long,
  val isVideo: Boolean,
  val durationMs: Long = 0L,
)

data class DeviceAudioItem(
  val id: Long,
  val uri: Uri,
  val title: String,
  val artist: String,
  val displayName: String,
  val mimeType: String,
  val sizeBytes: Long,
  val durationMs: Long,
)
```

- **`loadRecentVisualMedia(context: Context, limit: Int = 120): List<DeviceVisualMediaItem>`**:
  - کوئری سریع روی `MediaStore.Images.Media.EXTERNAL_CONTENT_URI` و `MediaStore.Video.Media.EXTERNAL_CONTENT_URI`، ادغام و مرتب‌سازی نزولی بر اساس `DATE_ADDED` و برش به `limit` آیتم جدیدتر (تا هیچ فشار حافظه یا لگ هنگام باز شدن شیت رخ ندهد).
  - هر کوئری درون `runCatching` باشد تا روی هیچ رام خاصی کرش نکند.
- **`loadAudioFiles(context: Context, limit: Int = 100): List<DeviceAudioItem>`**:
  - کوئری روی `MediaStore.Audio.Media.EXTERNAL_CONTENT_URI` مرتب‌شده بر اساس `DATE_ADDED DESC`.
- **helperهای بررسی مجوز:**
  - `hasVisualMediaPermission(context)`: بررسی `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` یا `READ_MEDIA_VISUAL_USER_SELECTED` روی API 33/34+، و `READ_EXTERNAL_STORAGE` روی API ≤ 32.
  - `visualMediaPermissionsToRequest(): Array<String>`
  - `hasAudioPermission(context)` و `audioPermissionToRequest(): String`

---

## بخش ۴: شیت پیوست کشویی سبک تلگرام (`TelegramAttachSheet.kt`)

### فایل جدید: `app/src/main/java/com/example/ui/components/TelegramAttachSheet.kt`

یک `ModalBottomSheet` یکپارچه، سریع و زیبا با طراحی دقیق مطابق شیت گالری تلگرام:

### ۴.۱. ساختار کلی شیت
- استفاده از `ModalBottomSheet` با:
  - `shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)`
  - `containerColor = extColors.surface` (در تم تیره `#141923`، در تم روشن `#FFFFFF`)
  - `dragHandle = { BottomSheetDefaults.DragHandle(...) }`
  - چیدمان ستونی ثابت با ارتفاع مناسب (`fillMaxHeight(0.72f)` در حالت نیمه‌باز و قابلیت گسترش تا `0.94f`):
    1. **بخش بالایی (`Modifier.weight(1f)`)**: محتوای تب انتخاب‌شده
    2. **خط جداکننده نازک (`HorizontalDivider(thickness = 0.5.dp)`)**
    3. **بخش پایینی (`navigationBarsPadding() + imePadding()`)**:
       - وقتی کاربر یک یا چند عکس/ویدیو در تب گالری انتخاب کرده است → **نوار ارسال رسانه انتخاب‌شده** (فیلد کپشن اختیاری + دکمه دایره‌ای آبی ارسال با بج تعداد فایل‌های انتخاب‌شده، یا نوار پیشرفت زنده و دکمه «لغو آپلود» هنگام آپلود)
       - در غیر این صورت → **نوار تب‌های افقی پایین شیت** (`TelegramAttachBottomBar`)!

### ۴.۲. نوار تب‌های افقی پایین شیت (`TelegramAttachBottomBar`)
دقیقاً مشابه نوار پایین اسکرین‌شات تلگرام (قابل اسکرول افقی، `LayoutDirection.Rtl`):

```kotlin
enum class AttachTab(val label: String) {
  GALLERY("گالری"),
  FILE("فایل"),
  MUSIC("موسیقی"),
  POLL("نظرسنجی"),
  CONTACT("مخاطب"),
  LINK("ارسال با لینک"),
}
```
- **ترتیب نمایش تب‌ها از راست به چپ:**
  1. **گالری** (`Icons.Rounded.Image`) — **تب پیش‌فرض**
  2. **فایل** (`Icons.Rounded.Description` / `Icons.Rounded.InsertDriveFile`)
  3. **موسیقی** (`Icons.Rounded.MusicNote`)
  4. **نظرسنجی** (`Icons.Rounded.Poll`) — *فقط زمانی نمایش داده شود که `canCreatePoll == true` (گروه یا کانال)*؛ با لمس آن شیت بسته و `onOpenCreatePoll()` صدا زده شود.
  5. **مخاطب** (`Icons.Rounded.AccountCircle`) — با لمس آن `onLoadContacts()` اجرا و لیست مخاطبین داخل همین تب نمایش داده شود.
  6. **ارسال با لینک** (`Icons.Rounded.Link`) — **آخرین گزینه در نوار پایین** (گزینه فرعی، دقیقاً مطابق خواسته کاربر).
- **ظاهر هر تب در نوار پایین:**
  - تب **فعال**: درون یک کپسول/قرص رنگی شیک (`RoundedCornerShape(22.dp)` با رنگ `extColors.accent.copy(alpha = 0.22f)` یا آبی تلگرامی ملایم، حاشیه لطیف و آیکون + متن با رنگ `extColors.accent` و `FontWeight.SemiBold`)، دقیقاً شبیه دکمه بیضی آبی «گالری» در اسکرین‌شات!
  - تب‌های **غیرفعال**: آیکون `22.dp` و برچسب `11.sp` زیر آن با رنگ `extColors.textSecondary`.

### ۴.۳. جزئیات هر تب داخل شیت

#### تب ۱ — «گالری» (پیش‌فرض، گرید ۳ ستونه + کاشی دوربین)
- **در صورت داشتن مجوز گالری:**
  - `LazyVerticalGrid(columns = GridCells.Fixed(3), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp), contentPadding = PaddingValues(2.dp))`
  - **آیتم اول (`item(key = "camera_tile")`)**: کاشی مربعی (`aspectRatio(1f)`) با پس‌زمینه تیره شیشه‌ای (`Color(0xFF262D38)` در تم تیره، `Color(0xFFE5EAF0)` در تم روشن)، آیکون بزرگ `Icons.Rounded.PhotoCamera` و برچسب ظریف «دوربین».
    - لمس روی آن: اگر مجوز `CAMERA` دارد، یک فایل موقت در `cacheDir/cardinal_temp/cam_<ts>.jpg` ساخته، URI آن را با `FileProvider.getUriForFile` تولید و `ActivityResultContracts.TakePicture()` را اجرا می‌کند؛ پس از گرفتن عکس، عکس به‌صورت خودکار به لیست انتخاب اضافه شده (یا مستقیم با نوار کپشن آماده ارسال می‌شود)! در صورت نبود مجوز `CAMERA`، ابتدا مجوز را درخواست می‌کند.
  - **آیتم‌های بعدی (`items(galleryItems, key = { it.id })`)**:
    - کاشی مربعی (`aspectRatio(1f)`) با پیش‌نمایش تصویر/ویدیو از طریق `AsyncImage` (Coil با `size(280)` برای اسکرول فوق‌العاده روان و بدون لگ!).
    - اگر آیتم ویدیو بود (`item.isVideo`): یک برچسب تیره نیمه‌شفاف کوچک در گوشه پایین-راست با آیکون `PlayArrow` و مدت زمان ویدیو (مثلاً `0:18`).
    - در گوشه بالا-چپ هر کاشی: **دایره انتخاب (`24.dp`)**:
      - حالت انتخاب‌نشده: دایره شفاف با پس‌زمینه `Color.Black.copy(alpha = 0.28f)` و حاشیه سفید `1.8.dp` (دقیقاً مشابه اسکرین‌شات تلگرام!).
      - حالت انتخاب‌شده: دایره پررنگ آبی `extColors.accent` با حاشیه سفید `1.5.dp` و عدد فارسی ترتیب انتخاب (`۱`، `۲`، ... حداکثر ۵ مورد هم‌زمان!) + حاشیه/مقیاس کوچک نرم روی عکس (`scale = 0.94f`).
  - همچنین یک دکمه متنی کوچک در بالای گرید (اختیاری در اندروید ۱۴ با دسترسی محدود `READ_MEDIA_VISUAL_USER_SELECTED`): «انتخاب عکس‌های بیشتر از گالری سیستمی» که `PickVisualMedia` را باز کند.
- **در صورت نداشتن مجوز گالری:**
  - نمایش یک صفحه راهنمای جمع‌وجور و شیک:
    - آیکون گالری + متن «برای مشاهده عکس‌ها و ویدیوهای گالری، دسترسی رسانه را فعال کنید»
    - دکمه اصلی: «دادن دسترسی گالری» (`visualPermLauncher.launch(...)`)
    - دکمه فرعی: «انتخاب مستقیم از گالری گوشی» (`ActivityResultContracts.PickMultipleVisualMedia(5)`) — حتی بدون دادن مجوز گالری هم کاربر بتواند عکس/ویدیو انتخاب و آپلود کند!
    - دکمه فرعی: «گرفتن عکس با دوربین»

- **آپلود چندتایی/تکی روی `pomf.lain.la` هنگام زدن دکمه ارسال در نوار پایین گالری:**
  - وقتی کاربر دکمه ارسال را زد، برای هر آیتم انتخاب‌شده به ترتیب:
    1. ابتدا اعتبارسنجی سریع با `pomfService.inspectUri(context, uri)` (اگر پسوندی مسدود بود خطای فارسی نمایش داده شود).
    2. نمایش نوار پیشرفت زنده در پایین شیت: `"در حال آپلود ۱ از ۳ — ۶۲٪"` + `LinearProgressIndicator` + دکمه **«لغو آپلود»**.
    3. آپلود مستقیم با `pomfService.uploadUri(context, uri, isVoice = false, onProgress = { ... })` و پس از موفقیت هر فایل، فراخوانی `onUploadedMedia(result, captionForFirstOrLast, uri)`!
    4. کپشن روی فایل اول (یا در حالت تک‌فایل روی همان فایل) ارسال شود و پس از پایان تمام فایل‌ها، شیت به‌صورت خودکار بسته شود.

#### تب ۲ — «فایل»
- دکمه کارت‌مانند برجسته در بالا: **«انتخاب فایل از حافظه گوشی»** (`ActivityResultContracts.OpenDocument()` با `arrayOf("*/*")`).
- نوار راهنمای خیلی جمع‌وجور (یک خط): `"آپلود روی pomf.lain.la تا ۱ GiB • برای اسناد/آرشیو از PDF یا 7z استفاده کنید"`.
- پس از انتخاب فایل:
  - نمایش کارت پیش‌نمایش فایل (نام، حجم، پسوند، دکمه حذف)
  - اعتبارسنجی فوری با `pomfService.inspectUri(context, uri)`: در صورت `Rejected` جعبه خطای قرمز واضح با پیشنهاد `.pdf`/`.7z`؛ در صورت `Warning` جعبه هشدار زرد؛ در صورت `Allowed` فعال شدن دکمه «آپلود و ارسال».
  - فیلد کپشن اختیاری + نوار پیشرفت زنده + دکمه «لغو آپلود».
- زیر آن (وقتی هنوز فایلی انتخاب نشده): لیست **«فایل‌های دانلودشده اخیر در کاردینال»** از `downloadManager.recordsFlow.take(8)` تا کاربر با یک لمس بتواند فایل‌هایی را که قبلاً دانلود کرده دوباره در چت بفرستد!

#### تب ۳ — «موسیقی»
- در بالا: دکمه کوچک «انتخاب فایل صوتی از حافظه» (`OpenDocument(arrayOf("audio/*"))`).
- اگر مجوز `READ_MEDIA_AUDIO` / `READ_EXTERNAL_STORAGE` موجود است: لیست فایل‌های صوتی گوشی از `DeviceMediaLoader.loadAudioFiles(context)` با آیکون دایره‌ای موسیقی، عنوان، خواننده، مدت زمان (`3:42`) و حجم (`4.2 MB`).
- اگر مجوز نبود: دکمه «نمایش لیست موسیقی‌های گوشی» (درخواست مجوز) + همان دکمه انتخاب دستی از حافظه.
- با لمس روی یک فایل صوتی: انتخاب و نمایش نوار ارسال با کپشن اختیاری + آپلود روی `pomf.lain.la` با پیشرفت زنده و دکمه لغو!

#### تب ۴ — «نظرسنجی»
- تنها در گروه‌ها و کانال‌ها (`chat?.type == "group" || chat?.type == "channel"`) در نوار پایین نمایش داده شود.
- با لمس آن، شیت فوراً بسته و `showCreatePollDialog = true` باز شود.

#### تب ۵ — «مخاطب»
- به محض ورود به تب، `onLoadContacts()` صدا زده شود.
- فیلد جستجوی سریع مخاطب در بالا + `LazyColumn` مخاطبین با آواتار، نام و شماره؛ لمس هر مخاطب مستقیم `onSendContact(contact.id)` را اجرا و شیت را می‌بندد!

#### تب ۶ — «ارسال با لینک» (آخرین تب نوار پایین — گزینه فرعی)
- تیتر کوتاه: «ارسال با لینک مستقیم (اختیاری)»
- فیلد آدرس (`https://...` با `isLtr = true`)
- چیپ‌های افقی انتخاب نوع: `تشخیص خودکار` | `تصویر` | `ویدیو` | `فایل`
- فیلد کپشن اختیاری + دکمه کوچک افزودن اسپویلر `||...||`
- دکمه «ارسال لینک» که `onSendLink(url, selectedType, caption)` را صدا می‌زند.

---

## بخش ۵: اتصال در `ChatDetailScreen.kt` و پاکسازی کد قدیمی

در `app/src/main/java/com/example/ui/screens/ChatDetailScreen.kt`:
1. بلوک قدیمی `if (showAttachSheet) { ... }` (که لیست «سیاست لینک‌محور کاردینال» را نشان می‌داد) و متغیر اضافه `showLinkMediaDialog` را **حذف و یکپارچه** کنید!
2. به جای آن، هنگام `showAttachSheet == true` مستقیم `TelegramStyleAttachSheet(...)` را نمایش دهید:
   ```kotlin
   if (showAttachSheet) {
     TelegramStyleAttachSheet(
       canCreatePoll = chat?.type == "group" || chat?.type == "channel",
       contacts = state.contacts,
       onDismiss = { showAttachSheet = false },
       onLoadContacts = { viewModel.loadContactsForShare() },
       onOpenCreatePoll = {
         showAttachSheet = false
         showCreatePollDialog = true
       },
       onSendContact = { contactUserId ->
         showAttachSheet = false
         viewModel.sendContactMessage(contactUserId)
       },
       onSendLink = { url, type, caption ->
         showAttachSheet = false
         viewModel.sendMediaLink(url, type, caption)
       },
       onUploadedMedia = { result, caption, _ ->
         viewModel.sendUploadedMedia(
           mediaUrl = result.url,
           messageType = result.messageType,
           filename = result.filename,
           sizeBytes = result.sizeBytes,
           caption = caption,
         )
         if (state.searchResults == null) {
           scope.launch { listState.animateScrollToItem(0) }
         }
       },
     )
   }
   ```
   > **نکته مهم در آپلود چندتایی گالری:** `onUploadedMedia` برای هر فایل پس از اتمام آپلود صدا زده می‌شود و خود `TelegramStyleAttachSheet` پس از پایان تمام فایل‌های انتخاب‌شده، `onDismiss()` را صدا می‌زند تا شیت بسته شود (بنابراین داخل `onUploadedMedia` نباید `showAttachSheet = false` بگذارید تا در حالت انتخاب چند عکس، آپلود عکس دوم و سوم قطع نشود!).

3. در `VoiceAndMediaComponents.kt`: اگر `PomfUploadAndLinkSheet` دیگر جایی استفاده نمی‌شود، می‌توان آن را حذف یا به عنوان fallback قدیمی پاکسازی کرد تا کد تمیز بماند (مطمئن شوید `VoiceMessageCard` و `VoiceRecordingComposerBar` در `VoiceAndMediaComponents.kt` کاملاً دست‌نخورده و سالم بمانند).

---

## بخش ۶: خلاصه فایل‌های جدید و ویرایش‌شده

| نوع | مسیر فایل | تغییرات |
|---|---|---|
| جدید | `app/src/main/java/com/example/data/media/DeviceMediaLoader.kt` | خواندن سریع و غیرمسدودکننده عکس، ویدیو و موسیقی گوشی از `MediaStore` + helperهای مجوز |
| جدید | `app/src/main/java/com/example/ui/components/TelegramAttachSheet.kt` | شیت کشویی سبک تلگرام با گرید ۳ ستونه گالری + کاشی دوربین + انتخاب چندتایی + تب‌های فایل، موسیقی، نظرسنجی، مخاطب و «ارسال با لینک» در نوار پایین |
| ویرایش | `app/build.gradle.kts` | `versionCode = 371`, `versionName = "3.7.1"` (حفظ کامل `signingConfigs`) |
| ویرایش | `app/src/main/AndroidManifest.xml` | افزودن مجوزهای `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `READ_MEDIA_AUDIO`, `READ_MEDIA_VISUAL_USER_SELECTED`, `READ_EXTERNAL_STORAGE (maxSdk 32)`, `CAMERA` (optional) |
| ویرایش | `app/src/main/java/com/example/ui/screens/ChatDetailScreen.kt` | انتقال آیکون سنجاق به داخل قرص کادر متن، آبی/سفید کردن دکمه دایره‌ای میکروفون/ارسال، حذف منوی قدیمی «سیاست لینک‌محور» و اتصال مستقیم به `TelegramStyleAttachSheet` |

---

## بخش ۷: چک‌لیست تست پیش از تحویل

پیش از پایان کار، پروژه را با `./gradlew assembleDebug` بیلد کنید و موارد زیر را تأیید نمایید:
1. در کادر پیام پایین، دکمه دایره‌ای آبی میکروفون/ارسال در سمت راست قرار دارد و آیکون سنجاق داخل قرص کادر متن (کنار دکمه میکروفون) قرار گرفته است؛ با تایپ حتی یک کاراکتر، میکروفون فوراً به ارسال تبدیل می‌شود.
2. با لمس آیکون سنجاق، دیگر هیچ منوی قدیمی «سیاست لینک‌محور» باز نمی‌شود؛ بلکه مستقیماً `TelegramStyleAttachSheet` با گرید ۳ ستونه گالری + کاشی دوربین و نوار تب‌های افقی پایین (**گالری | فایل | موسیقی | نظرسنجی | مخاطب | ارسال با لینک**) باز می‌شود.
3. انتخاب ۱ یا چند عکس/ویدیو از گرید گالری (با دایره انتخاب شماره‌دار) نوار کپشن و ارسال را نشان می‌دهد و فایل‌ها را بدون Python و مستقیماً از طریق `PomfUploadService` با نوار پیشرفت زنده و قابلیت لغو آپلود و ارسال می‌کند.
4. تب‌های «فایل»، «موسیقی»، «نظرسنجی»، «مخاطب» و گزینه فرعی «ارسال با لینک» در انتهای نوار پایین همگی بدون خطا کار می‌کنند.
5. تمام امکانات `v3.7.0` (ضبط و پخش وویس، دانلود درون‌برنامه‌ای، مدیریت دانلودها در تنظیمات، Fast-Scroll و `signingConfigs`) کاملاً سالم و بدون تغییر مخرب باقی مانده‌اند.
