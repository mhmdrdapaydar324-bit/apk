# پرامپت دقیق و جراحی‌شده پیاده‌سازی Cardinal Android `v4.1.0` (روی پایه دقیق کامیت `6eed587`)

> **نسخه هدف:** `versionCode = 410`, `versionName = "4.1.0"` در `app/build.gradle.kts`  
> **پایه دقیق کد:** ریپوزیتوری `https://github.com/mhmdrdapaydar324-bit/apk` در کامیت `6eed587` (`v4.0.0`)  
> **هماهنگی با وب `v3.9.1`:** سمت وب همزمان با قوانین Unified Plan (`bindLocalTracksOnTransceivers`), اولویت کُدک `VP8` / `H264 Baseline`, و سقف بیت‌ریت `650 kbps` (`640×480@24fps`) به‌روزرسانی شده است.

لطفاً ۵ محور زیر را با دقت کامل، بدون حذف هیچ قابلیت موجود، و با تست کامل بیلد (`./gradlew assembleDebug`) پیاده‌سازی کن.

---

## محور ۱: رفع نرسیدن تصویر تماس تصویری از نسخه وب به نسخه اندروید (WebRTC Unified Plan + Decoder Compatibility)

### ریشه‌ی دقیق مشکل در کامیت `6eed587`
1. **نقض قانون Unified Plan (RFC 8829) هنگام Answerer بودن (`CardinalCallManager.kt` خطوط 934–960 و 1020–1065):**
   - در `createPeerConnection(peerId, receiveOnly)`، اندروید حتی وقتی **Answerer (`myUserId > peerId`)** است، پیشاپیش قبل از دریافت `Offer` وب، متدهای `pc.addTrack(...)` / `pc.addTransceiver(...)` را صدا می‌زند.
   - وقتی `Offer` وب Chrome می‌رسد و `pc.setRemoteDescription(remoteOffer)` اجرا می‌شود، در Unified Plan ترنسیورهای جدیدی برای m-line های Offer ساخته می‌شوند و ترک‌ها/جهت‌ها با ترنسیورهای قبلی قاطی شده یا روی جهت `recvonly` / بدون مچ شدن گیر می‌کنند.
2. **ناسازگاری کُدک و دیکدر سخت‌افزاری گوشی‌های اندروید با بیت‌استریم ارسالی Chrome وب (`CardinalCallManager.kt` خط 590):**
   - خط 590:
     ```kotlin
     val encoderFactory = DefaultVideoEncoderFactory(egl.eglBaseContext, true, true)
     val decoderFactory = DefaultVideoDecoderFactory(egl.eglBaseContext)
     ```
   - فعال بودن `enableH264HighProfile = true` و نبود **Software Decoder Fallback** مطمئن در برابر کُدک‌های ارسالی Chrome (مثل VP9 / H.264 High Profile / AV1) باعث می‌شود روی بسیاری از گوشی‌های اندروید (به‌ویژه مدل‌های پایین و متوسط)، دیکدر سخت‌افزاری روی فریم‌های وب خطا بدهد و تصویر وب روی اندروید سیاه بماند (در حالی که Android↔Android و Android→Web و Web↔Web سالم‌اند).

### تغییرات الزامی

#### ۱.۱ اصلاح `CardinalCallManager.kt`
1. **تغییر Encoder/Decoder Factory و اولویت VP8 برای سازگاری ۱۰۰٪ با وب (`ensureWebRtcInitialized` خط 590):**
   - `enableH264HighProfile` را **`false`** کن:
     ```kotlin
     val encoderFactory = DefaultVideoEncoderFactory(egl.eglBaseContext, true, false)
     ```
   - یک **`SafeVideoDecoderFactory(eglBaseContext: EglBase.Context)`** پیاده‌سازی کن که `DefaultVideoDecoderFactory(eglBaseContext)` و `SoftwareVideoDecoderFactory()` را ترکیب کند:
     - برای **`VP8`** ابتدا `SoftwareVideoDecoderFactory` یا `DefaultVideoDecoderFactory` با Fallback خودکار به `SoftwareVideoDecoderFactory` در صورت `null` یا خطا برگرداند (VP8 روی تمام گوشی‌های اندروید ۱۰۰٪ بدون صفحه سیاه کار می‌کند).
     - `getSupportedCodecs()` را طوری مرتب کن که **`VP8`** در صدر، سپس **`H264`** (فقط پروفایل غیر-High) و بقیه در انتها قرار بگیرند!
   - همچنین یک تابع کمکی `preferVp8InSdp(sdp: String): String` اضافه کن که خط `m=video ...` را در SDP ارسالی (Offer و Answer) طوری مرتب کند که payload type های `VP8` (و `rtx` متناظرش) در ابتدای لیست قرار بگیرند تا Chrome وب همیشه کُدک `VP8` (سازگار ۱۰۰٪ با اندروید) ارسال کند!
2. **رعایت قانون طلایی Unified Plan در `createPeerConnection` و `handleIncomingSignal` (`CardinalCallManager.kt` خطوط 934–1070):**
   - در `createPeerConnection(peerId, receiveOnly)`:
     - فقط زمانی که **`isInitialOfferer = (myUserId > 0L && myUserId < peerId)`** است، پیشاپیش `addTrack` / `addTransceiver` را اجرا کن!
     - اگر **`!isInitialOfferer`** (یعنی اندروید Answerer است)، `PeerConnection` را بدون اضافه کردن transceiver پیش‌دستانه بساز!
   - تابع کمکی `bindLocalTracksToMatchedTransceivers(pc: PeerConnection, receiveOnly: Boolean)` اضافه کن که روی `pc.transceivers` بگردد:
     - برای transceiver با `mediaType == MEDIA_TYPE_AUDIO`:
       - اگر `!receiveOnly && localAudioTrack != null` → `tr.direction = SEND_RECV` و `tr.sender.setTrack(localAudioTrack, false)`.
       - در غیر این صورت → `tr.direction = RECV_ONLY` و `tr.sender.setTrack(null, false)`.
     - برای transceiver با `mediaType == MEDIA_TYPE_VIDEO`:
       - اگر `!receiveOnly && _state.value.isVideoOn && localVideoTrack != null` → `tr.direction = SEND_RECV` و `tr.sender.setTrack(localVideoTrack, false)`.
       - در غیر این صورت → `tr.direction = RECV_ONLY` و `tr.sender.setTrack(null, false)`.
   - در `handleIncomingSignal` شاخه `"offer", "renegotiate"`، **بلافاصله درون `onSetSuccess()` بعد از `pc.setRemoteDescription(remoteDesc)` و قبل از `pc.createAnswer(...)`**:
     - `bindLocalTracksToMatchedTransceivers(pc, _state.value.chatType == "channel" && !_state.value.canSpeak)` را صدا بزن!
     - سپس برای هر video transceiver که `tr.receiver.track() as? VideoTrack` غیر-null دارد، آن را هم در `remoteVideoTracks[peerId]` ثبت کن (محکم‌کاری مضاعف در صورت fire نشدن مجدد `onTrack`!).
     - سپس `createAnswer` و اعمال `preferVp8InSdp(answer.description)` و `setLocalDescription`!
3. **محکم‌کاری دریافت ویدیوی ریموت (`onTrack` / `onAddTrack`):**
   - هر وقت یک `VideoTrack` در `onTrack` یا `onAddTrack` دریافت شد:
     - حتماً `track.setEnabled(true)` بزن.
     - آن را در `remoteVideoTracks[peerId] = track` ذخیره کن و `remoteVideoTracksVersion + 1` را حتماً آپدیت کن.
     - در `CardinalCallOverlays.kt`: برای نمایش ویدیوی ریموت ۱:۱ (`ActiveCallScreen` خط 338)، از `RendererCommon.ScalingType.SCALE_ASPECT_FIT` (یا دکمه‌ی کوچک تغییر حالت Fit ↔ Fill مثل وب!) استفاده کن تا تصویر عریض وب روی صفحه عمودی گوشی اندروید هم کامل و بدون بریدگی نمایش داده شود (برای PiP خود کاربر همچنان `SCALE_ASPECT_FILL` بماند).

---

## محور ۲: به‌روزرسانی خودکار شماره نسخه در منوی کشویی (Drawer) و تنظیمات

### علت مشکل در کامیت `6eed587`
- در `HomeScreen.kt` خط **503**: شماره نسخه به‌صورت ثابت نوشته شده است:
  ```kotlin
  text = "کاردینال — نسخه 3.5.5",
  ```
- در `ProfileAndSettingsScreen.kt` خط **654**: شماره نسخه به‌صورت ثابت `"4.0.0"` نوشته شده است.

### تغییرات الزامی
1. در `app/build.gradle.kts`:
   - `versionCode = 410`
   - `versionName = "4.1.0"`
2. در **`HomeScreen.kt` خط 503**:
   - `import com.example.BuildConfig` را اضافه کن و خط 503 را به شکل زیر پویا کن:
     ```kotlin
     text = "کاردینال — نسخه ${BuildConfig.VERSION_NAME}",
     ```
3. در **`ProfileAndSettingsScreen.kt` خط 654**:
   - به جای `"4.0.0"` از **`BuildConfig.VERSION_NAME`** استفاده کن تا در تمام نسخه‌های آینده همواره همگام باشد!

---

## محور ۳: رفع توقف لود گالری در شیت سنجاق (`TelegramAttachSheet`) هنگام اسکرول به پایین

### ریشه‌ی دقیق باگ در کامیت `6eed587`
در **`TelegramAttachSheet.kt` خطوط 171–201**:
```kotlin
val shouldLoadMoreGallery by remember(hasMoreGallery, isLoadingGallery, isLoadingMoreGallery, galleryItems.size) {
  derivedStateOf { ... && !isLoadingMoreGallery && ... }
}

LaunchedEffect(shouldLoadMoreGallery, nextImageOffset, nextVideoOffset) {
  if (shouldLoadMoreGallery) {
    isLoadingMoreGallery = true // <--- باعث می‌شود shouldLoadMoreGallery از true به false تغییر کند!
    val page = DeviceMediaLoader.loadVisualMediaPage(...) // <--- Coroutine همین‌جا CANCEL می‌شود!
    ...
    isLoadingMoreGallery = false // <--- هرگز اجرا نمی‌شود! isLoadingMoreGallery برای ابد true می‌ماند!
  }
}
```
به محض اینکه کاربر به نزدیکی انتهای ۹۰ آیتم اول می‌رسد، ست شدن `isLoadingMoreGallery = true` مقدار کلید `shouldLoadMoreGallery` را تغییر داده و `LaunchedEffect` را **وسط اجرای `loadVisualMediaPage` کنسل می‌کند** و چون `try/finally` وجود ندارد، `isLoadingMoreGallery` برای همیشه روی `true` قفل می‌شود و دیگر هیچ رسانه‌ای لود نمی‌شود!

### تغییرات الزامی
1. **بازنویسی مکانیزم Pagination در `TelegramAttachSheet.kt` (جایگزینی خطوط 170–205):**
   - هرگز `isLoadingMoreGallery` یا `shouldLoadMoreGallery` را کلید `LaunchedEffect` نکن!
   - به جای آن از یک `LaunchedEffect(activeTab, hasVisualPerm)` واحد با **`snapshotFlow`** و **`try / finally`** استفاده کن:
     ```kotlin
     LaunchedEffect(activeTab, hasVisualPerm) {
       if (activeTab != AttachTab.GALLERY || !hasVisualPerm) return@LaunchedEffect
       snapshotFlow {
         val info = galleryGridState.layoutInfo
         val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
         val total = info.totalItemsCount
         Triple(lastVisible, total, galleryItems.size)
       }
         .distinctUntilChanged()
         .collect { (lastVisible, total, count) ->
           if (
             hasMoreGallery &&
               !isLoadingGallery &&
               !isLoadingMoreGallery &&
               count > 0 &&
               lastVisible >= (total - 18).coerceAtLeast(0)
           ) {
             isLoadingMoreGallery = true
             try {
               val page =
                 DeviceMediaLoader.loadVisualMediaPage(
                   context = context,
                   pageSize = 90,
                   imageOffset = nextImageOffset,
                   videoOffset = nextVideoOffset,
                 )
               val existingIds = galleryItems.mapTo(HashSet(galleryItems.size + page.items.size)) { it.id }
               val fresh = page.items.filter { it.id !in existingIds }
               if (fresh.isNotEmpty()) {
                 galleryItems = galleryItems + fresh
               }
               nextImageOffset = page.nextImageOffset
               nextVideoOffset = page.nextVideoOffset
               hasMoreGallery = page.hasMore && (fresh.isNotEmpty() || page.nextImageOffset > nextImageOffset || page.nextVideoOffset > nextVideoOffset)
             } finally {
               isLoadingMoreGallery = false
             }
           }
         }
     }
     ```
   - *(نکته دقت در مقایسه offset: قبل از آپدیت `nextImageOffset` مقدار قبلی `prevImgOff = nextImageOffset` و `prevVidOff = nextVideoOffset` را ذخیره کن تا شرط `hasMoreGallery = page.hasMore && (fresh.isNotEmpty() || page.nextImageOffset > prevImgOff || page.nextVideoOffset > prevVidOff)` دقیق باشد و هرگز loop بی‌نهایت نسازد!)*
   - در پایین `LazyVerticalGrid` (وقتی `isLoadingMoreGallery == true`) یک `item(span = { GridItemSpan(maxLineSpan) }, key = "gallery_loading_more")` با `CircularProgressIndicator` کوچک نمایش بده تا کاربر بازخورد لود صفحه بعد را ببیند.
2. **بهینه‌سازی `DeviceMediaLoader.kt` و Thumbnail های گرید گالری:**
   - در `DeviceMediaLoader.kt`:
     - روی Android 11+ (`Build.VERSION.SDK_INT >= Build.VERSION_CODES.R`) در صورت امکان از `Bundle` با `ContentResolver.QUERY_ARG_LIMIT = pageSize + 1`، `ContentResolver.QUERY_ARG_OFFSET = offset` و `ContentResolver.QUERY_ARG_SORT_COLUMNS = arrayOf(DATE_ADDED, _ID)` و `QUERY_ARG_SORT_DIRECTION = QUERY_SORT_DIRECTION_DESCENDING` استفاده کن (و روی API < 30 همان fallback امن `cursor.moveToPosition` با فیلتر `SIZE > 0`) تا وقتی کاربر تا آیتم ۵۰۰ یا ۲۰۰۰ اسکرول می‌کند، کوئری MediaStore هر بار کل ۵۰۰۰ ردیف را نخواند و زیر 15ms پاسخ دهد!
     - ردیف‌های با `size <= 0L` یا فایل‌های pending (`IS_PENDING == 1` در API 29+) را رد کن.
   - در `TelegramAttachSheet.kt` (خطوط 460–505):
     - روی `items(galleryItems, key = { it.id }, contentType = { if (it.isVideo) "vid" else "img" })` حتماً `contentType` بگذار.
     - در `ImageRequest.Builder(context)`: `.bitmapConfig(Bitmap.Config.RGB_565)` (در گوشی‌های `isLowRamProfile`), `.size(thumbPx, thumbPx)`, `.precision(Precision.INEXACT)`, `.crossfade(false)` قرار بده و به جای `animateFloatAsState` روی تک‌تک آیتم‌ها، وقتی `isSelected` ساده است مستقیم `scale = if (isSelected) 0.94f else 1f` اعمال کن تا اسکرول گالری روی گوشی ضعیف کاملاً ۶۰ فریم و بی‌توقف باشد.

---

## محور ۴: رفع خطای «تلاش مجدد» روی وب‌سایت‌های کند در پخش ویدیو (`CardinalVideoCache.kt` + `CardinalVideoPlayerDialog`)

### ریشه‌ی دقیق مشکل در کامیت `6eed587`
1. `CardinalVideoCache.kt` خط 53 مستقیم از `app.sharedOkHttpClient` استفاده می‌کند که `connectTimeout = 25s` و `readTimeout = 30s` دارد و هدر **`Accept-Encoding: identity`** ندارد (برخی وب‌سایت‌ها وقتی `gzip` مذاکره شود یا بافر دیر ارسال شود روی `CacheDataSource` خطا می‌دهند).
2. در `CardinalComponents.kt` خط 2951 (`CardinalVideoPlayerDialog`):
   - از `ProgressiveMediaSource.Factory` با **`DefaultLoadErrorHandlingPolicy`** پیش‌فرض استفاده شده که تنها پس از ۳ خطا/timeout کوتاه بلافاصله `onPlayerError` را شلیک می‌کند و پیغام «خطا / تلاش مجدد» نشان می‌دهد — حتی وقتی سرور فقط کند است و لینک کاملاً سالم است!
   - هیچ **Auto-Fallback** از `CacheDataSource` به `OkHttpDataSource` مستقیم وجود ندارد (برخی سرورهای ویدیو به درخواست‌های Range چندتکه‌ای `CacheDataSource` حساس‌اند و خطای HTTP/EOF می‌دهند درحالی‌که با استریم مستقیم سالم پخش می‌شوند).

### تغییرات الزامی
1. **ارتقای `CardinalVideoCache.kt`:**
   - یک `OkHttpClient` اختصاصی استریم ویدیو بساز (مشتق‌شده از `baseClient.newBuilder()` تا `ConnectionPool` مشترک بماند اما تایم‌اوت‌های مخصوص وب‌سایت‌های کند داشته باشد):
     ```kotlin
     fun createVideoStreamHttpClient(baseClient: OkHttpClient): OkHttpClient =
       baseClient.newBuilder()
         .connectTimeout(60, TimeUnit.SECONDS)
         .readTimeout(90, TimeUnit.SECONDS)
         .writeTimeout(60, TimeUnit.SECONDS)
         .callTimeout(0, TimeUnit.SECONDS) // بدون محدودیت کل مدت پخش ویدیو!
         .retryOnConnectionFailure(true)
         .followRedirects(true)
         .followSslRedirects(true)
         .build()
     ```
   - روی `OkHttpDataSource.Factory(streamClient)` هدرهای پیش‌فرض مرورگر را ست کن:
     ```kotlin
     .setDefaultRequestProperties(
       mapOf(
         "Accept" to "*/*",
         "Accept-Encoding" to "identity",
         "Connection" to "keep-alive",
       )
     )
     ```
   - علاوه بر `createDataSourceFactory` (با `CacheDataSource`)، متد **`createDirectDataSourceFactory(okHttpClient)`** (بدون `CacheDataSource` — مستقیم `OkHttpDataSource`) را هم برای Auto-Fallback اضافه کن!
2. **ساخت `SlowServerLoadErrorHandlingPolicy` در `CardinalVideoCache.kt`:**
   - ارث‌بری از `DefaultLoadErrorHandlingPolicy(minLoadableRetryCount = 8)`:
     - برای `HttpDataSource.InvalidResponseCodeException` با کدهای قطعی غیرقابل‌بازیابی (`404`, `403`, `410`, `401`) فقط پس از ۲ تلاش `C.TIME_UNSET` برگردان (الکی صبر نکند).
     - برای **تایم‌اوت‌ها، خطاهای شبکه، `SocketTimeoutException`، `EOFException`، و کدهای `408 / 429 / 500 / 502 / 503 / 504`**: تا **۸ بار تلاش خودکار پشت‌پرده** با تاخیر تصاعدی ایمن (`minOf(6000L, 1200L * errorCount)`) برگردان تا سرورهای کند فرصت کامل پاسخگویی داشته باشند و کاربر الکی پیام خطا نبیند!
3. **ارتقای `CardinalVideoPlayerDialog` در `CardinalComponents.kt`:**
   - اضافه کردن `DefaultLoadControl` بهینه روی `ExoPlayer.Builder(context)`:
     ```kotlin
     val loadControl =
       DefaultLoadControl.Builder()
         .setBufferDurationsMs(
           /* minBufferMs = */ 3_000,
           /* maxBufferMs = */ 45_000,
           /* bufferForPlaybackMs = */ 1_000,
           /* bufferForPlaybackAfterRebufferMs = */ 2_000,
         )
         .build()
     ```
   - استفاده از **`DefaultMediaSourceFactory(dataSourceFactory).setLoadErrorHandlingPolicy(SlowServerLoadErrorHandlingPolicy())`** (به‌جای محدود شدن به `ProgressiveMediaSource`) تا لینک‌های ویدیویی مختلف (MP4, MKV, WebM, MOV, و حتی redirectهای بدون پسوند) بدون خطا تشخیص داده شوند.
   - **Auto-Fallback هوشمند در `onPlayerError`:**
     - متغیر `var useDirectFallback by remember(playbackUri, retryNonce) { mutableStateOf(false) }` و `var autoFallbackAttempted by remember(playbackUri, retryNonce) { mutableStateOf(false) }`:
     - اگر در حالت استریم (`!useLocal`) با `CacheDataSource` خطا رخ داد و هنوز `autoFallbackAttempted == false` بود:
       - **بدون نشان دادن صفحه خطا به کاربر**، خودکار `autoFallbackAttempted = true` و `useDirectFallback = true` کن (پلیر یک بار مستقیم با `createDirectDataSourceFactory` بدون کش رنج، از همان `currentPosition` تلاش مجدد می‌کند!).
     - فقط اگر هر دو مسیر (با ۸ بار retry و fallback مستقیم) شکست خوردند، کارت خطای فارسی همراه با دکمه «تلاش مجدد» و «باز کردن در پخش‌کننده دستگاه» نشان بده.
   - **UX بهتر هنگام لود از وب‌سایت‌های کند:**
     - اگر `isBuffering` بیشتر از ۴ ثانیه طول کشید، زیر `CircularProgressIndicator` یک برچسب ظریف و آرام‌بخش نشان بده: **«در حال دریافت ویدیو از سرور... لطفاً چند لحظه صبر کنید»** تا کاربر متوجه شود پلیر در حال انتظار هوشمند است و هنگ نکرده.

---

## محور ۵: بهینه‌سازی عمیق‌تر اسکرول در گوشی‌های مدل پایین (`ChatDetailScreen`, `HomeScreen`, `CardinalApplication`, `CardinalComponents`)

### گلوگاه‌های واقعی باقی‌مانده در کامیت `6eed587`
1. **`CompositionLocalProvider(LocalIsChatScrolling provides isChatListScrolling)` در `ChatDetailScreen.kt` خط 2421:**
   - با هر بار تغییر `listState.isScrollInProgress` (دقیقاً لحظه شروع لمس برای اسکرول و لحظه توقف اسکرول!)، کل درخت زیر `LazyColumn` و همه حباب‌های قابل‌مشاهده همزمان recompose می‌شوند که دقیقاً روی گوشی‌های ضعیف باعث پرش فریم می‌شود!
2. **هزینه‌ی `pointerInput` روی تک‌تک رویدادهای لمس در `ChatDetailScreen.kt` خطوط 2430–2655:**
   - هندلر `Swipe-to-Reply` روی **هر لمس عمودی عادی** (قبل از اینکه اصلاً بفهمد حرکت افقی است یا عمودی!) `listState.layoutInfo.visibleItemsInfo` را اسکن می‌کند و کل لیست `latestDisplayedMessages` را به‌صورت خطی (`for (i in msgs.indices)`) جستجو می‌کند!
3. **باقی‌ماندن `recordsByUrlMap`, `savedGifsList`, `recentEmojis` در ریشه‌ی `ChatDetailScreen` (خطوط 275–292):**
   - هر تغییر کوچک در این Flow ها ریشه‌ی `ChatDetailScreen` را recompose می‌کند.
4. **`contentType` فاقد جهت پیام (`isMine`) در `ChatDetailScreen.kt` خط 2684:**
   - حباب‌های ورودی (با آواتار، چیدمان چپ و رنگ متفاوت) و حباب‌های خروجی هر دو یک `contentType` یکسان دارند و Compose هنگام اسکرول مجبور به تخریب و بازسازی درخت داخلی آن‌ها می‌شود.
5. **تشخیص محدود `isLowRamProfile` و `beyondViewportPageCount = 1` در `HomeScreen.kt` خط 954:**
   - بسیاری از گوشی‌های مدل پایین اندروید ۱۲–۱۴ دارای رم ۳ یا ۴ گیگابایت هستند اما `am.isLowRamDevice == false` و `memoryClass == 256/384` دارند و بهینه‌سازی‌های Low-RAM روی آن‌ها فعال نمی‌شود؛ همچنین `HorizontalPager` صفحه Home همیشه ۳ صفحه همزمان را در حافظه نگه می‌دارد.

### تغییرات الزامی
1. **حذف کامل `LocalIsChatScrolling` Recomposition Storm (`CardinalComponents.kt` خط 248 + `ChatDetailScreen.kt` خط 2421):**
   - `LocalIsChatScrolling` را به **`staticCompositionLocalOf<() -> Boolean> { { false } }`** تغییر بده (یا یک holder با `State<Boolean>` پاس بده بدون اینکه `CompositionLocalProvider` روی مقدار `Boolean` تغییر کند!).
   - در `ChatDetailScreen.kt` خط 2421، به جای `val isChatListScrolling by remember { derivedStateOf { listState.isScrollInProgress } }`، یک lambda پایدار پاس بده:
     ```kotlin
     val scrollQuery = remember(listState) { { listState.isScrollInProgress } }
     CompositionLocalProvider(LocalIsChatScrollingProvider provides scrollQuery) {
       LazyColumn(...)
     }
     ```
   - فقط دو جایی که واقعاً نیاز دارند (`GifVideoPlayer` و `MediaCard` در `CardinalComponents.kt`) داخل `LaunchedEffect` با `snapshotFlow { scrollQuery() }.distinctUntilChanged()` وضعیت اسکرول را بخوانند — نتیجه: **۰ (صفر!) Recomposition روی حباب‌های پیام هنگام شروع و توقف اسکرول!**
2. **صفر کردن سربار `Swipe-to-Reply` در اسکرول عمودی (`ChatDetailScreen.kt` خطوط 2540–2620):**
   - یک `val messageById = remember(displayedMessages) { displayedMessages.associateBy { it.id } }` بساز (`latestMessageById by rememberUpdatedState(messageById)`).
   - در `awaitEachGesture` مربوط به Swipe-to-Reply:
     - **تا وقتی کاربر واقعاً حرکت افقی به چپ (`dxAccum < -touchSlop && abs(dxAccum) > abs(dyAccum)`) را شروع نکرده است، هیچ دسترسی به `listState.layoutInfo` و هیچ جستجویی روی پیام‌ها انجام نده!**
     - فقط وقتی حرکت افقی قفل (`locked = true`) شد، یک بار `hitKey` را از `down.position.y` پیدا کن و با `latestMessageById[hitKey]` در $O(1)$ پیام هدف را بگیر!
     - در `detectDragGesturesAfterLongPress` هم از `latestMessageById` استفاده کن.
3. **تفکیک `contentType` بر اساس `isMine` و وجود ریپلای (`ChatDetailScreen.kt` خط 2684):**
   ```kotlin
   contentType = { _, msg ->
     val base = when (msg.messageType) {
       "system" -> 0
       "text" -> 1
       "image", "image_link" -> 2
       "video", "video_link" -> 3
       "audio", "voice", "voice_link" -> 4
       "file", "document", "file_link" -> 5
       "poll" -> 6
       "contact" -> 7
       "sticker" -> 8
       "deleted" -> 9
       "gif_link" -> 11
       else -> 10
     }
     val dirOffset = if (msg.isMine) 100 else 0
     val replyOffset = if (msg.replyTo != null || msg.replyToId != null) 20 else 0
     dirOffset + replyOffset + base
   }
   ```
4. **ایزوله‌سازی کامل State های سنگین از ریشه‌ی `ChatDetailScreen.kt` (خطوط 275–292):**
   - `recentEmojis` و `savedGifsList` را از ریشه‌ی `ChatDetailScreen` بردار و فقط درون Composable پنل اموجی/گیف (`if (showEmojiTray)`) collect کن.
   - به جای ساخت `recordsByUrlMap` در ریشه‌ی `ChatDetailScreen`، در `CardinalDownloadManager` یک `recordsByUrlFlow: StateFlow<Map<String, DownloadedFileRecord>>` (یا lookup سریع در `MediaCard` با `remember(safeMediaUrl) { downloadManager.observeRecord(safeMediaUrl) }.collectAsStateWithLifecycle(...)`) قرار بده تا با دانلود یک فایل، کل لیست پیام‌ها recompose نشود!
5. **گسترش هوشمند `isLowRamProfile` و بهینه‌سازی `HomeScreen.kt` و Coil (`CardinalApplication.kt` + `HomeScreen.kt`):**
   - در `CardinalApplication.onCreate()`:
     ```kotlin
     isLowRamProfile = runCatching {
       val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
       if (am == null) false
       else {
         val memInfo = ActivityManager.MemoryInfo()
         am.getMemoryInfo(memInfo)
         val totalGb = memInfo.totalMem.toDouble() / (1024.0 * 1024.0 * 1024.0)
         am.isLowRamDevice || am.memoryClass <= 256 || totalGb <= 4.3
       }
     }.getOrDefault(false)
     ```
   - در `HomeScreen.kt` خط 954:
     - `beyondViewportPageCount = if (CardinalApplication.isLowRamProfile) 0 else 1`!
     - در `LazyColumn` لیست چت‌ها: اضافه کردن `LazyListPrefetchStrategy(nestedPrefetchItemCount = if (CardinalApplication.isLowRamProfile) 1 else 2)` روی `rememberLazyListState`.
   - در `CardinalComponents.kt` (`CardinalAvatar` و تصاویر داخل حباب):
     - روی `isLowRamProfile`: `crossfade(false)`، `bitmapConfig(Bitmap.Config.RGB_565)`، و تنظیم دقیق `.size(px, px).precision(Precision.EXACT)` برای آواتارها، و صفر کردن `shadowElevation` حباب‌ها و دکمه‌های شناور (`0.dp`) در `isLowRamProfile` تا GPU گوشی‌های مدل پایین مجبور به کشیدن سایه‌های نرمِ گران روی هر فریم اسکرول نشود!

---

## چک‌لیست نهایی قبل از تحویل
- [ ] `versionCode = 410` و `versionName = "4.1.0"` در `app/build.gradle.kts`.
- [ ] تماس تصویری **وب → اندروید** (در هر دو حالت: وب زنگ بزند یا اندروید زنگ بزند، و روشن کردن دوربین وسط تماس صوتی) تصویر وب را با کُدک VP8 بدون صفحه سیاه روی اندروید نمایش می‌دهد؛ حالات Android↔Android، Android→Web، و Web↔Web همچنان ۱۰۰٪ سالم‌اند.
- [ ] در منوی کشویی (`HomeScreen.kt`) و صفحه تنظیمات (`ProfileAndSettingsScreen.kt`) نسخه به‌صورت خودکار از `BuildConfig.VERSION_NAME` (`4.1.0`) نمایش داده می‌شود.
- [ ] در شیت سنجاق (`TelegramAttachSheet`) کاربر می‌تواند تا انتهای کل گالری (صدها و هزاران عکس و ویدیو) بدون گیرکردن یا متوقف شدن لود به پایین اسکرول کند.
- [ ] پخش ویدیو از وب‌سایت‌های کند تا ۹۰ ثانیه تایم‌اوت و ۸ بار تلاش خودکار + Auto-Fallback مستقیم دارد و بدون نمایش خطای زودهنگام پخش می‌شود.
- [ ] اسکرول لیست پیام‌ها و صفحه اصلی روی گوشی‌های ضعیف (۴ گیگ رم و کمتر) بدون Recomposition استورم `LocalIsChatScrolling` و بدون سربار Swipe-to-Reply در اسکرول عمودی بسیار روان‌تر اجرا می‌شود.
- [ ] پروژه بدون خطای کامپایل (`./gradlew assembleDebug`) بیلد می‌شود.
