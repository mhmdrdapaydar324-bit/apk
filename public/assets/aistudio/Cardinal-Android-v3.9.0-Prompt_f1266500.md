# پرامپت پیاده‌سازی نسخه `v3.9.0` اپلیکیشن اندروید کاردینال (Cardinal Android)

**هدف:** اعمال دقیق ۵ اصلاح و قابلیت کلیدی بر روی ریپوزیتوری فعلی اندروید کاردینال (`https://github.com/mhmdrdapaydar324-bit/apk` — پایه: commit `a201029`، همگام با **Backend PHP + Web `v3.8.0`**):

1. **رفع قطعی مشکل عضویت در کانال/گروه خصوصی و لینک‌های دعوت** (همگام با رفع باگ 500 سرور و تکمیل جریان کلاینت اندروید).
2. **رفع کامل تماس صوتی، تماس تصویری و تماس گروهی/کانال (Pure P2P WebRTC — Android ↔ Android و Android ↔ Web)**.
3. **آپلود مستقیم فایل عکس پروفایل از گالری/دوربین برای خود کاربر، گروه و کانال** (حذف وابستگی به وارد کردن URL دستی، با فشرده‌سازی سبک و رعایت کامل دسترسی ادمین `can_change_info`).
4. **افزودن تنظیم «حریم خصوصی تماس‌ها» (`call_privacy`) در بخش امنیت و حریم خصوصی** (گزینه‌های `همه` / `مخاطبین` / `هیچ‌کس` با پیش‌فرض **`contacts` / مخاطبین**، هماهنگ با سرور `v3.8.0`).
5. **رفع کامل لگ اسکرول در گروه‌ها روی دستگاه‌های با رم پایین (Low-RAM 2–4GB)** با حذف Recompositionهای غیرضروری، بهینه‌سازی آواتار گروهی، پنجره‌ی لغزان پیام‌ها در رم و کنترل حافظه Coil.

---

## قوانین و محدودیت‌های پروژه (حتماً رعایت شود)
- **تطابق کامل با معماری فعلی `a201029`**: Kotlin، Jetpack Compose، Material 3، Retrofit + Moshi (`NetworkModule.kt`)، Room، Coil (`CardinalApplication.kt`)، و WebRTC (`io.github.webrtc-sdk:android` در `CardinalCallManager.kt`).
- **عدم افشای نام سرویس‌های آپلود جانبی در UI**: در پیام‌ها، دیالوگ‌ها و دکمه‌های کاربری هیچ نام دامنه یا سرویس آپلود بیرونی نمایش داده نشود؛ فقط متن فارسی تمیز کاردینال استفاده شود.
- **حفظ سازگاری کامل با سرور `v3.8.0`**: تمام کلیدهای JSON دقیقاً با بک‌اند `v3.8.0` منطبق باشند.
- قبل از تحویل نهایی حتماً `./gradlew :app:compileDebugKotlin` و تست‌های مرتبط را اجرا کنید تا صفر خطای کامپایل وجود داشته باشد.

---

## بخش ۱: رفع کامل عضویت در کانال/گروه خصوصی از طریق لینک دعوت

> **یادداشت مهم بک‌اند (`v3.8.0`):** ریشه‌ی خطای 500 سرور در `GET /api/v1/chats/invite/{code}` (فراخوانی متد ناموجود `Helpers::isHeavyAvatar`) در بک‌اند `v3.8.0` برطرف شده و علاوه بر آن، آبجکت `chat` داخل پاسخ `previewInviteCode` اکنون فیلد `invite_code` را نیز شامل می‌شود و `POST /api/v1/chats/invite/{code}` هیچ‌گاه `chat: null` برنمی‌گرداند.

### اصلاحات الزامی سمت اندروید:
1. **`app/src/main/java/com/example/util/AdTargetParser.kt` (و هر محل استخراج کد دعوت):**
   - متد `extractInviteCode(raw: String)` را مقاوم‌سازی کنید تا علاوه بر فرمت‌های فعلی، کاراکترهای نامرئی فارسی/RTL (`\u200B-\u200F`, `\u202A-\u202E`, `\uFEFF`)، پارامترهای کوئری (`?around_id=...`) و پسوند شماره پیام (`CODE/123`) را تمیز حذف کرده و صرفاً کد دعوت معتبر `[A-Za-z0-9_-]{4,64}` را استخراج کند.
2. **`app/src/main/java/com/example/data/remote/CardinalApiService.kt` و `CardinalRepository.kt`:**
   - در `joinByInvite(code: String)` (فراخوانی `POST chats/invite/{code}`): اگر سرور به دلیل proxy یا فایروال، `POST` بدون بدنه را رد کرد، یک بدنه JSON خالی (`@Body body: Map<String, String> = mapOf("code" to code)`) ارسال کنید تا `Content-Length` معتبر باشد (بک‌اند `v3.8.0` هم `{code}` در مسیر و هم `code` در body را می‌پذیرد).
   - در `ChatDetailScreen.kt` (حالت `state.isPreview`): هنگامی که کاربر روی دکمه **«عضویت در کانال / گروه»** در نوار پایین پیش‌نمایش کلیک می‌کند، اگر `chat.inviteCode` یا `pendingInviteCode` موجود است (یعنی از طریق لینک خصوصی وارد شده)، مستقیماً `mainViewModel.joinFromInvitePreview(inviteCode)` (endpoint `POST chats/invite/{code}`) را صدا بزند، نه `joinChannel(chatId)` خالی را! و اگر `joinChannel(chatId)` صدا زده شد و `inviteCode` موجود بود، آن را در body ارسال کند.
3. **`app/src/main/java/com/example/ui/viewmodel/MainViewModel.kt`:**
   - در `openInvitePreview(code, aroundId, onAlreadyMember)` و `joinFromInvitePreview(code, onJoined)`:
     - از پیام خطای دقیق سرور (`res.message`) در دیالوگ استفاده شود و اگر `res.data.isMember && res.data.chat != null` بود بلافاصله چت را باز کند و `repo.refreshChats()` را در پس‌زمینه همگام سازد.
     - هنگام موفقیت `joinByInvite`، چت جدید را بلافاصله در کش محلی (`repo.upsertChat(res.data.chat)` یا `repo.refreshChats()`) قرار داده و کاربر را وارد کانال/گروه کند بدون اینکه خطای «گفت‌وگو یافت نشد» رخ دهد.

---

## بخش ۲: رفع کامل تماس صوتی، تصویری و گروهی/کانال (Pure P2P WebRTC)

> **تطابق با سرور `v3.8.0`:** سرور `v3.8.0` خطای 500 تماس (`Helpers::computeUserBadges`) را برطرف کرده، هر دو فیلد `type`/`signal_type` و `since_signal_id`/`after_signal_id` را می‌پذیرد، `payload` سیگنال‌ها را همیشه به‌صورت JSON String برمی‌گرداند، فیلد `username` را هرگز `null` ارسال نمی‌کند، و پاسخ `poll` و `calls/active` را دقیقاً مطابق DTOهای اندروید برمی‌گرداند.

### باگ‌های واقعی موجود در `CardinalCallManager.kt` (`a201029`) که باید حتماً برطرف شوند:

1. **باگ #1 — فیلتر نشدن شرکت‌کنندگان `ringing` در `startPollingLoop` و `syncPeerConnections` (`CardinalCallManager.kt` خطوط 630 و 678):**
   - **مشکل فعلی:** در تماس 1:1 وقتی هنوز مخاطب پاسخ نداده (`callee.state == "ringing"`), `data.participants.size` برابر 2 است! بنابراین اپلیکیشن پیش از پاسخ مخاطب وارد `CallPhase.ACTIVE` شده و برای کاربری که هنوز نپیوسته `PeerConnection` می‌سازد و Offer ارسال می‌کند!
   - **اصلاح دقیق:**
     - تعریف `val joinedParticipants = data.participants.filter { it.state.equals("joined", ignoreCase = true) }`.
     - در `startPollingLoop`: تغییر وضعیت به `CallPhase.ACTIVE` در تماس خصوصی (`private`) فقط زمانی انجام شود که `data.status.equals("active", ignoreCase = true)` یا `joinedParticipants.size >= 2` باشد!
     - به `syncPeerConnections(...)` **فقط `joinedParticipants`** را پاس دهید تا هیچ `PeerConnection` و Offerی پیش از پیوستن واقعی طرف مقابل ساخته نشود!

2. **باگ #2 — افزودن `JavaAudioDeviceModule` + مدیریت صحیح `AudioManager` و Speaker/Earpiece (`CardinalCallManager.kt` خطوط 500–515):**
   - در `ensureWebRtcInitialized()`:
     - ساخت `JavaAudioDeviceModule.builder(appContext).setUseHardwareAcousticEchoCanceler(true).setUseHardwareNoiseSuppressor(true).createAudioDeviceModule()` و پاس دادن آن به `PeerConnectionFactory.builder().setAudioDeviceModule(adm)`.
   - ساخت helper مدیریت صدا (`configureAudioForCall(isVideoCall: Boolean)` و `restoreAudioAfterCall()`):
     - ذخیره وضعیت قبلی `audioManager.mode` و `isSpeakerphoneOn`، درخواست AudioFocus (`AudioManager.AUDIOFOCUS_GAIN_TRANSIENT` با `USAGE_VOICE_COMMUNICATION`)، تنظیم `audioManager.mode = AudioManager.MODE_IN_COMMUNICATION`.
     - پیش‌فرض اسپیکر: برای تماس تصویری `true` و برای تماس صوتی `false` (گوشی).
     - در `toggleSpeaker()` و روی Android 12+ (`API >= 31`) از `setCommunicationDevice(...)` با fallback به `isSpeakerphoneOn` استفاده کنید تا دکمه بلندگو در اندروید 12–15 واقعاً صدا را بین گوشی و اسپیکر جابه‌جا کند!
     - در `leaveCall()` / `cleanupLocalCall()` حتماً `audioManager.mode = AudioManager.MODE_NORMAL`، `clearCommunicationDevice()` (API 31+) و رها کردن AudioFocus انجام شود.

3. **باگ #3 — Perfect Negotiation (ضد collision) + ICE Restart + سازگاری 100% با Web (`CardinalCallManager.kt` خطوط 700–885):**
   - در `handleIncomingSignal`:
     - پشتیبانی از `when (signal.type.lowercase())` برای `"offer", "renegotiate"` و `"answer"` و `"ice", "ice_candidate"`.
     - **Perfect Negotiation:** تعریف `val isPolite = myUserId > peerId`. هنگام دریافت `"offer"` / `"renegotiate"` اگر `pc.signalingState() != PeerConnection.SignalingState.STABLE`:
       - اگر `!isPolite` → این offer متعارض را نادیده بگیرید (peer مؤدب offer ما را خواهد پذیرفت).
       - اگر `isPolite` → ابتدا `pc.setLocalDescription(rollbackObserver, SessionDescription(SessionDescription.Type.ROLLBACK, ""))` انجام داده و سپس `setRemoteDescription` + `createAnswer` اجرا شود.
     - هنگام دریافت `"answer"` فقط اگر `pc.signalingState() == PeerConnection.SignalingState.HAVE_LOCAL_OFFER` بود `setRemoteDescription` انجام شود.
   - **ICE Restart خودکار:** در `PeerConnection.Observer.onIceConnectionChange`:
     - وقتی `newState == PeerConnection.IceConnectionState.FAILED` شد و `myUserId < peerId` بود (حداکثر ۲ بار با تاخیر ۱ ثانیه)، `createAndSendOffer(peerId, pc, iceRestart = true)` (اضافه کردن `MediaConstraints.KeyValuePair("IceRestart", "true")`) اجرا شود.
   - **Transceiver ویدیو در تماس صوتی:** در `createPeerConnection(..., receiveOnly = false)` اگر `_state.value.isVideoOn == false` بود، یک `RtpTransceiver` ویدیو با جهت `RECV_ONLY` اضافه کنید تا اگر طرف مقابل (وب یا اندروید) وسط تماس صوتی دوربین خود را روشن کرد بلافاصله تصویرش دریافت شود.
   - در `startLocalVideoCapture()`:
     - بررسی `if (Camera2Enumerator.isSupported(appContext)) Camera2Enumerator(appContext) else Camera1Enumerator(true)` تا روی دستگاه‌های قدیمی‌تر دوربین بدون کرش باز شود.
     - پس از اتصال `localVideoTrack` به `PeerConnection`ها (از طریق یافتن `video` transceiver و `sender.setTrack(vTrack, false)` + تغییر جهت به `SEND_RECV` یا `pc.addTrack`), حتماً **`renegotiateAllPeers()`** را فراخوانی کنید تا طرف مقابل (مخصوصاً وب) فوراً تصویر دوربین را دریافت کند!
   - در `onAddTrack(receiver, streams)`: اگر `track is AudioTrack` بود `track.setEnabled(true)` را تضمین کنید.
   - در `CallParticipantDto` و `CallDetailDto` (`ApiModels.kt`): فیلدهای `state: String = "joined"` و `username: String? = null` (nullable با پیش‌فرض `""`) باشند تا هیچ‌گونه کرش Moshi رخ ندهد.
   - در `CardinalApiService.kt` / `SendCallSignalRequest`: هر دو فیلد `@Json(name = "type") val type: String` و `@Json(name = "signal_type") val signalType: String = type` ارسال شود.

4. **مجوزهای زمان اجرا و Foreground/WakeLock (`MainActivity.kt` / `ChatDetailScreen.kt` / `CardinalCallOverlays.kt`):**
   - پیش از شروع تماس صوتی، مجوز `RECORD_AUDIO` و پیش از شروع تماس تصویری (یا روشن کردن دوربین در تماس گروهی)، هر دو مجوز `RECORD_AUDIO` و `CAMERA` با `ActivityResultContracts.RequestMultiplePermissions()` درخواست شوند و در صورت رد شدن، پیام راهنمای واضح فارسی نمایش داده شود.
   - هنگامی که سرور در تماس 1:1 خطای `403 CALL_PRIVACY_RESTRICTED` برمی‌گرداند (مثلاً «کاربر دریافت تماس را فقط برای مخاطبین خود مجاز کرده است»)، پیام دقیق سرور به‌صورت Banner/Toast واضح به کاربر نمایش داده شده و overlay تماس باز نشود.

---

## بخش ۳: آپلود مستقیم فایل عکس پروفایل (خود کاربر، گروه و کانال)

کاربران دیگر نباید مجبور به وارد کردن URL دستی برای عکس پروفایل باشند و باید بتوانند در هر ۴ محل زیر مستقیماً فایل تصویر را از گالری/دستگاه انتخاب و آپلود کنند:

1. **ساخت helper فشرده‌سازی و آپلود آواتار (`app/src/main/java/com/example/data/media/AvatarUploadHelper.kt` یا متدی در `PomfUploadService.kt`):**
   - ورودی: `(context: Context, imageUri: Uri, onProgress: (Int) -> Unit)`.
   - **فشرده‌سازی هوشمند روی دستگاه (`Dispatchers.IO`):**
     - خواندن ابعاد تصویر با `BitmapFactory.Options(inJustDecodeBounds = true)` و محاسبه `inSampleSize` برای حداکثر `640×640` پیکسل (جلوگیری کامل از OOM روی گوشی‌های کم‌رم!).
     - اعمال چرخش صحیح EXIF (`ExifInterface` در صورت وجود یا پشتیبانی) و فشرده‌سازی به فایل موقت JPEG با کیفیت `85%` (حجم نهایی حدود `35–120 KB`).
     - اگر فایل انتخاب‌شده GIF انیمیشنی با حجم زیر `1.5 MB` بود، بدون تخریب فریم‌ها مستقیم آپلود شود.
   - **آپلود از طریق بک‌اند (`POST /api/v1/media/upload` با فیلد `purpose=avatar`) یا سرویس آپلود فعلی اپلیکیشن** (ترجیحاً `PomfUploadService` موجود یا endpoint `/api/v1/media/upload` با `purpose=avatar` که سرور `v3.8.0` پشتیبانی می‌کند، با پاک کردن فایل موقت پس از اتمام آپلود).
   - خروجی: `AvatarUploadResult(url: String, sizeBytes: Long)` تا هر دو مقدار `avatar_url` و `avatar_size_bytes` به سرور ارسال شوند (سرور `v3.8.0` فیلد اختیاری `avatar_size_bytes` را در `UpdateProfileRequest`, `CreateGroupRequest`, `CreateChannelRequest`, `UpdateChatRequest` می‌پذیرد تا ذخیره‌سازی آنی و بدون تأخیر `HEAD` باشد!).

2. **اضافه کردن `avatar_size_bytes` اختیاری به Request DTOها (`ApiModels.kt`):**
   - در `UpdateProfileRequest`, `CreateGroupRequest`, `CreateChannelRequest`, `UpdateChatRequest`: افزودن `@Json(name = "avatar_size_bytes") val avatarSizeBytes: Long? = null`.

3. **یکپارچه‌سازی UI در تمام ۴ نقطه (با `ActivityResultContracts.PickVisualMedia(ImageOnly)` یا `GetContent("image/*")`):**
   - **نقطه ۱ — پروفایل خود کاربر (`ProfileAndSettingsScreen.kt`):**
     - در دیالوگ ویرایش پروفایل (`showEditProfileDialog`) و همچنین با آیکون دوربین روی آواتار بزرگ بالای صفحه تنظیمات:
       - جایگزینی فیلد متنی خشک «لینک تصویر پروفایل» با پیش‌نمایش دایره‌ای زنده + دکمه **«انتخاب و آپلود عکس»** (نمایش درصد پیشرفت/لودینگ حین آپلود) + دکمه **«حذف عکس»** (ارسال `avatar_url = null`).
       - پس از آپلود موفق، بلافاصله آواتار در پروفایل و کش کاربر به‌روزرسانی شود.
   - **نقطه ۲ — ساخت گروه جدید (`HomeScreen.kt` → `CreateGroupDialog`):**
     - جایگزینی فیلد متنی URL با کامپوننت مشترک **AvatarPickerRow** (دایره پیش‌نمایش + دکمه «انتخاب عکس گروه» + درصد آپلود + دکمه «حذف») و پاس دادن `avatarUrl` و `avatarSizeBytes` به `viewModel.createGroup(...)`.
   - **نقطه ۳ — ساخت کانال جدید (`HomeScreen.kt` → `CreateChannelDialog`):**
     - دقیقاً همان کامپوننت **AvatarPickerRow** برای عکس کانال و پاس دادن `avatarUrl` و `avatarSizeBytes` به `viewModel.createChannel(...)`.
   - **نقطه ۴ — ویرایش گروه و کانال (`ChatInfoScreen.kt` → `showEditChatDialog` و کلیک روی آواتار هدر):**
     - **رعایت دقیق دسترسی (`canChangeInfo`):** دکمه/آیکون تغییر عکس **فقط** زمانی نمایش داده و فعال باشد که کاربر مالک (`owner`) یا مدیر دارای دسترسی `can_change_info` باشد!
     - درون `EditChatDialog` (و یا با کلیک روی دکمه دوربین روی آواتار چت در صورت داشتن `canChangeInfo`)، کامپوننت **AvatarPickerRow** جایگزین فیلد متنی URL شود و پس از آپلود/حذف، `PUT /api/v1/chats/{id}` با `avatar_url` و `avatar_size_bytes` ارسال و UI فوراً رفرش شود.

---

## بخش ۴: تنظیم «حریم خصوصی تماس‌ها» در بخش امنیت و حریم خصوصی (پیش‌فرض: مخاطبین)

> **تطابق با سرور `v3.8.0`:** ستون `call_privacy` در جدول `users` با پیش‌فرض `'contacts'` ایجاد شده، در `UserDto` برگردانده می‌شود، در `PUT /api/v1/users/me` پذیرفته می‌شود، و در `POST /api/v1/chats/{id}/calls` برای تماس‌های 1:1 اعمال می‌گردد.

### تغییرات دقیق در اندروید:
1. **`app/src/main/java/com/example/data/model/ApiModels.kt`:**
   - در `UserDto`: افزودن:
     - `@Json(name = "call_privacy") val callPrivacy: String = "contacts"`
     - `@Json(name = "can_call") val canCall: Boolean? = null`
   - در `UpdateProfileRequest`: افزودن:
     - `@Json(name = "call_privacy") val callPrivacy: String? = null`
2. **`app/src/main/java/com/example/ui/screens/ProfileAndSettingsScreen.kt` (بخش امنیت و حریم خصوصی):**
   - دقیقاً بعد از `PrivacySelectorRow` مربوط به `forward_privacy` (حدود خط 921)، یک `HorizontalDivider` و یک `PrivacySelectorRow` جدید اضافه کنید:
     - **عنوان:** `"تماس‌ها (چه کسانی می‌توانند با من تماس بگیرند)"`
     - **زیرعنوان:** `"چه کسانی مجاز به برقراری تماس صوتی یا تصویری مستقیم با شما باشند؟ (پیش‌فرض: مخاطبین)"`
     - **`currentValue`:** `me.callPrivacy.ifBlank { "contacts" }`
     - **اکشن انتخاب (`"everybody"`, `"contacts"`, `"nobody"`):** فراخوانی `repo.updateMe(UpdateProfileRequest(callPrivacy = value))` و نمایش `"تنظیم حریم خصوصی تماس ذخیره شد."` + `refreshExtra()`.
3. **بازخورد شفاف هنگام تماس با کاربری که حریم خصوصی تماس را محدود کرده:**
   - در `CardinalCallManager.startCall(...)`: وقتی `repo.startCall(...)` خطا برمی‌گرداند (`ApiResult.Error`، مثلاً `CALL_PRIVACY_RESTRICTED` با کد 403)، پیام دقیق سرور (`res.message`) را از طریق callback یا `_state` error / snackbar به کاربر نمایش دهید و هرگز روی حالت زنگ خوردن گیر نکند!

---

## بخش ۵: رفع قطعی لگ اسکرول در گروه‌ها در دستگاه‌های با رم پایین (Low-RAM Optimization)

در بررسی کد واقعی `a201029` (`ChatDetailScreen.kt`, `CardinalComponents.kt`, `CardinalApplication.kt`, `ChatViewModel.kt`) ۶ علت اصلی لگ اسکرول در **گروه‌ها** روی گوشی‌های کم‌رم شناسایی شد که همه باید با هم اصلاح شوند:

### 1. حذف Recomposition سراسری `LazyColumn` هنگام آپدیت‌های پس‌زمینه (`ChatDetailScreen.kt` خطوط 2750–2830 و 4364+)
- **علت واقعی:** در `itemsIndexed`، آبجکت ناپایدار `currentUser = mainState.currentUser` (که با هر تیک سینک و تغییر `lastSeenAt` عوض می‌شود!) مستقیماً به تک‌تک `MessageBubbleItem`ها پاس داده می‌شود؛ این باعث می‌شود Compose نتواند هیچ حبابی را در گروه skip کند!
- **اصلاح دقیق:**
  - پارامتر `currentUser: UserDto?` را از `MessageBubbleItem` **حذف** کنید و به جای آن فقط ۴ فیلد ساده و پایدار (`@Immutable` / primitives) پاس دهید:
    - `currentUserName: String`
    - `currentUserAvatarUrl: String?`
    - `currentUserAvatarColor: String?`
    - `currentUserAvatarIsHeavy: Boolean`
    - `currentUserIsSupportBot: Boolean`
    که در بالای `ChatDetailScreen` با `remember` استخراج شده‌اند!
  - مقدار `resolvedMediaUrl` را به جای ۳ بار فراخوانی `Formatters.resolveMediaUrl(raw)` در خطوط 2809–2820 داخل `itemsIndexed`, **فقط یک بار** با `remember(msg.media?.url) { msg.media?.url?.let { Formatters.resolveMediaUrl(it) ?: it } }` محاسبه کنید!
  - `mainState.activeChatSenderBadges`, `activeChatReactions`, `activeChatViews`, `activeChatPolls` را با `remember` دقیق per-item و بدون خواندن کل `mainState` در بدنه `LazyColumn` مدیریت کنید تا آپدیت یک پیام در گروه، کل ۲۰ ردیف دیگر صفحه را recompose نکند!

### 2. سبک‌سازی شدید `CardinalAvatar` داخل لیست پیام‌های گروه (`CardinalComponents.kt` خطوط 484–730)
- **علت واقعی:** در گروه‌ها کنار هر گروه پیام، یک `CardinalAvatar(size = 30.dp / 34.dp)` با `AsyncImage` + `ringBitmap` رندر می‌شود. تخصیص `ARGB_8888` و ساخت `Bitmap` برای حلقه ده‌ها کاربر مختلف هنگام اسکرول سریع باعث GC pause پشت‌سرهم در گوشی‌های 2–4GB RAM می‌شود!
- **اصلاح دقیق:**
  - اضافه کردن پارامتر `compactListMode: Boolean = false` به `CardinalAvatar` (و فعال کردن آن برای آواتارهای کنار پیام در `MessageBubbleItem` در گروه‌ها).
  - در `CardinalAvatarInner`:
    - در حالت `compactListMode` (یا `size <= 36.dp`): استفاده از **`bitmapConfig(Bitmap.Config.RGB_565)`** (نصف مصرف رم!)، `size(targetPx, targetPx)` با سقف حداکثر `96px` در دستگاه‌های کم‌رم (`isLowRamProfile`), `Precision.INEXACT`, `allowHardware(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)` و `crossfade(false)`!
  - برای حلقه‌های VIP (`renderAvatarRingBitmap`):
    - حتماً یک **`LruCache<Long, ImageBitmap>` ثابت** (حداکثر ۱۲ ورودی — کلید ترکیبی `effectiveRing.ordinal` + `sizePx` + `strokePx`) استفاده کنید تا برای ده‌ها پیام در گروه، فقط **یک بار** بیت‌مپ حلقه ساخته و به اشتراک گذاشته شود (صفر تخصیص جدید در هر اسکرول)!
  - خواندن `LocalIsChatScrolling.current` را **هرگز** در بدنه `MessageBubbleItem` انجام ندهید؛ فقط درون کامپوننت‌های مدیای سنگین (مانند `LoopingGifVideoBox` و انیمیشن‌های GIF) استفاده شود تا شروع/توقف اسکرول کل لیست گروه را recompose نکند!

### 3. پنجره‌ی لغزان پیام‌ها در رم (`ChatViewModel.kt`)
- **علت واقعی:** در گروه‌های شلوغ وقتی کاربر به بالا اسکرول می‌کند و چند بار `loadOlderMessages()` اجرا می‌شود، لیست `ChatUiState.messages` تا صدها/هزاران `MessageDto` در رم رشد می‌کند و علاوه بر رم، محاسبات `dayHeadersByIndex` / `firstInGroupByIndex` / `lastInGroupByIndex` در هر تغییر سنگین می‌شوند.
- **اصلاح دقیق:**
  - تشخیص پروفایل رم پایین (`val isLowRam = (app as? CardinalApplication)?.isLowRamProfile == true` — شامل `am.isLowRamDevice || am.memoryClass <= 256`).
  - تعریف سقف پنجره زنده در حافظه:
    - روی دستگاه‌های کم‌رم: **`MAX_IN_MEMORY_MESSAGES = 140`** (صفحه‌بندی `loadOlder` در هر مرحله 35 پیام).
    - روی دستگاه‌های عادی: **`MAX_IN_MEMORY_MESSAGES = 280`**.
  - هنگامی که تعداد پیام‌ها هنگام `loadOlderMessages()` از سقف گذشت، قدیمی‌ترین یا دورترین پیام‌های سمت پایین لیست trim شده و `hasMoreNewer = true` / `isDetachedWindow = true` علامت‌گذاری شود تا با دکمه اسکرول به پایین (`snapBackToLatest()`) فوراً به جدیدترین پیام‌ها برگردد!

### 4. کنترل دقیق کش Coil، کانکشن‌های موازی تصویر و Prefetch در رم پایین (`CardinalApplication.kt` + `ChatDetailScreen.kt`)
- **`CardinalApplication.kt`:**
  - فیلد `val isLowRamProfile: Boolean` را `public` (خواندنی) کنید و شرط آن را به `am.isLowRamDevice || am.memoryClass <= 256` گسترش دهید (بسیاری از گوشی‌های 3–4GB RAM مقدار `memoryClass == 256` دارند).
  - روی `okHttpClient` مخصوص Coil، یک `Dispatcher` اختصاصی با `maxRequests = if (isLowRamProfile) 12 else 24` و `maxRequestsPerHost = if (isLowRamProfile) 5 else 10` تنظیم کنید تا هنگام اسکرول سریع در گروه، ۳۰ درخواست دانلود آواتار همزمان شبکه و حافظه را قفل نکنند!
  - در `MemoryCache.Builder(this)`:
    - در `isLowRamProfile`: `maxSizePercent(0.08)` و `weakReferencesEnabled(false)` (جلوگیری از GC thrashing).
  - در `ImageLoader.Builder(this)`: `bitmapConfig(if (isLowRamProfile) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888)` برای تمام تصاویر بدون کانال آلفا (با حفظ `allowRgb565(true)`).
- **`ChatDetailScreen.kt` (تنظیمات `LazyColumn` و GIF/Video در رم پایین):**
  - روی `isLowRamProfile`:
    - هنگام استفاده از `rememberLazyListState` (در Compose Foundation 1.7+) از `LazyListPrefetchStrategy(nestedPrefetchItemCount = 1)` استفاده کنید تا پیش‌رندر بیش از حد خارج از صفحه انجام نشود.
    - در `LoopingGifVideoBox` و نمایشگرهای GIF انیمیشنی: روی دستگاه‌های کم‌رم، هنگام اسکرول (`LocalIsChatScrolling.current == true`) پخش و دیکد فریم جدید را فوراً مکث کنید و همزمان بیش از **۱ ویدیو/گیف** در viewport پخش نشود!
    - افکت‌های گرافیکی غیرضروری روی حباب‌های پیام در گروه (مثل سایه‌های چندلایه یا انیمیشن‌های پالس تکراری) در حالت `isLowRamProfile` به رسم ساده و تخت تبدیل شوند.

---

## چک‌لیست تست و تحویل نهایی (QA)
پس از پیاده‌سازی، تمام موارد زیر را بررسی و تأیید کنید:
1. **کانال خصوصی:** کلیک روی لینک دعوت کانال خصوصی (با حساب غیرعضو) → باز شدن پیش‌نمایش بدون هیچ «خطای سرور» → کلیک روی «عضویت در کانال» → عضویت فوری و باز شدن کانال.
2. **تماس‌ها (P2P):**
   - تماس صوتی 1:1 (Android ↔ Android و Android ↔ Web): زنگ خوردن واقعی تا لحظه پاسخ، صدای شفاف دوطرفه، کارکرد دکمه‌های بی‌صدا و اسپیکر/گوشی.
   - تماس تصویری 1:1 (Android ↔ Android و Android ↔ Web): تصویر دوطرفه، روشن/خاموش کردن دوربین در حین تماس، چرخش دوربین.
   - تماس گروهی و ویس‌چت زنده کانال: پیوستن چند نفر، حالت شنونده و درخواست صحبت ✋، صدور اجازه صحبت توسط ادمین.
3. **آپلود عکس پروفایل:** انتخاب مستقیم فایل از گالری در (الف) ویرایش پروفایل خود کاربر، (ب) ساخت گروه جدید، (ج) ساخت کانال جدید، (د) ویرایش اطلاعات گروه/کانال توسط مالک/ادمین دارای دسترسی `can_change_info` — و نبود دکمه تغییر عکس برای عضو عادی/ادمین بدون دسترسی.
4. **حریم خصوصی تماس:** مشاهده گزینه «تماس‌ها» در امنیت و حریم خصوصی با مقدار پیش‌فرض **«مخاطبین»**؛ تست تماس از حساب غیرمخاطب (نمایش خطای حریم خصوصی ۴۰۳)، تغییر به «همه» (برقراری تماس)، تغییر به «هیچ‌کس» (مسدود شدن تماس).
5. **اسکرول گروه روی رم پایین:** اسکرول سریع در گروه شلوغ با ده‌ها عضو دارای آواتار و مدیا بدون فریز، بدون افزایش بی‌رویه رم و بدون پرش FPS.
6. **کامپایل بدون خطا:** اجرای `./gradlew :app:compileDebugKotlin` با نتیجه `BUILD SUCCESSFUL`.
