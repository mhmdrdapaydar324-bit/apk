# پرامپت کامل و جراحی‌شده پیاده‌سازی Cardinal Android `v4.0.0` (روی پایه دقیق کامیت `33b1d50`)

> **نسخه هدف:** `versionCode = 400`, `versionName = "4.0.0"` در `app/build.gradle.kts`  
> **پایه دقیق کد:** ریپوزیتوری `https://github.com/mhmdrdapaydar324-bit/apk` در کامیت `33b1d50` (`v3.9.0`)  
> **هماهنگی ۱۰۰٪ با بک‌اند و وب `v3.9.0`:** تمام تغییرات API زیر همین الان در سرور PHP `v3.9.0` پیاده‌سازی و فعال شده‌اند (`can_manage_voice_chats`, `POST /calls/{id}/kick`, `my_state`/`is_kicked`, و اصلاح همگام ویدیوکال وب).

لطفاً ۵ محور زیر را با دقت کامل، بدون حذف هیچ قابلیت موجود، بدون شکستن هیچ قرارداد API یا Room Schema، و با رعایت کامل قوانین Jetpack Compose و WebRTC پیاده‌سازی کن و در پایان `assembleDebug` (یا تست بیلد) را بدون خطا تحویل بده.

---

## محور ۱: رفع کامل فریز دوربین کاربر (نمایش فقط فریم اول) و قطع/نشان‌ندادن تصویر طرف مقابل در تماس تصویری (WebRTC)

### ریشه‌ی دقیق باگ‌ها در کامیت `33b1d50`
1. **فاجعه‌ی Z-Order و `release()` اشتباهی در `WebRtcVideoView` (`CardinalCallOverlays.kt` خطوط 722–751):**
   - `DisposableEffect(videoTrack, eglContext)` هنگام تغییر `videoTrack` متد `rendererRef?.release()` را صدا می‌زند، اما `AndroidView` بازسازی نمی‌شود! نتیجه: همان `SurfaceViewRenderer` که همین الان `release()` شده روی صفحه باقی می‌ماند و روی **فریم اول فریز** می‌شود!
   - همچنین در `ActiveCallScreen` (خطوط 338 و 462)، دو `SurfaceViewRenderer` روی هم قرار می‌گیرند (ویدیوی ریموت تمام‌صفحه + دوربین خود کاربر در پنجره PiP) بدون اینکه روی PiP متد `setZOrderMediaOverlay(true)` ست شود؛ در اندروید دو `SurfaceView` هم‌تراز باعث تداخل Surface، سیاه‌شدن ویدیو ریموت یا فریز فریم اول می‌شوند.
2. **Race Condition مرگبار در `CardinalCallManager.kt` خطوط 521–529 (`enterCallSession`):**
   - `startLocalVideoCapture()` داخل `scope.launch(Dispatchers.Main)` به‌صورت ناهمزمان اجرا می‌شود، در حالی که خط 528 (`syncPeerConnections(...)`) **بلافاصله قبل از آماده شدن `localVideoTrack`** روی ترد فعلی اجرا می‌شود!
   - در نتیجه `createPeerConnection()` خط 850 به‌دلیل `localVideoTrack == null` فقط یک transceiver `RECV_ONLY` می‌سازد و Offer اول را **بدون ویدیو** می‌فرستد؛ سپس چند میلی‌ثانیه بعد `renegotiateAllPeers()` در حالت `HAVE_LOCAL_OFFER` اجرا شده و با Glare/Collision دراپ می‌شود و ویدیو هیچ‌وقت به وب یا اندروید طرف مقابل نمی‌رسد!
3. **نبود `pendingRenegotiate` و تکرار ساخت `SurfaceTextureHelper` / `CameraCapturer`:**
   - اگر هنگام `renegotiateAllPeers()` وضعیت `pc.signalingState() != PeerConnection.SignalingState.STABLE` باشد، Offer مجدد گم می‌شود.
   - اگر `startLocalVideoCapture()` دوباره صدا زده شود بدون چک کردن وجود `cameraCapturer` فعال، فریم‌های دوربین قفل می‌شوند.

### تغییرات الزامی

#### ۱.۱ اصلاح `CardinalCallOverlays.kt` (`WebRtcVideoView` و `ActiveCallScreen`)
- امضای `WebRtcVideoView` را به این شکل اصلاح کن و از `key(eglContext)` استفاده کن تا `SurfaceViewRenderer` فقط یک بار به ازای هر `eglContext` ساخته شود و هرگز با عوض شدن `videoTrack` آزاد (`release`) نشود:
  ```kotlin
  @Composable
  private fun WebRtcVideoView(
    videoTrack: VideoTrack,
    eglContext: EglBase.Context,
    mirror: Boolean,
    isOverlay: Boolean = false,
    modifier: Modifier = Modifier,
  ) {
    var rendererRef by remember(eglContext) { mutableStateOf<SurfaceViewRenderer?>(null) }

    // فقط attach/detach کردن sink به track — هرگز اینجا renderer.release() صدا نزن!
    DisposableEffect(rendererRef, videoTrack) {
      val renderer = rendererRef
      if (renderer != null) {
        runCatching {
          videoTrack.setEnabled(true)
          videoTrack.addSink(renderer)
        }
      }
      onDispose {
        if (renderer != null) {
          runCatching { videoTrack.removeSink(renderer) }
        }
      }
    }

    key(eglContext) {
      AndroidView(
        modifier = modifier,
        factory = { ctx ->
          SurfaceViewRenderer(ctx).apply {
            if (isOverlay) {
              setZOrderMediaOverlay(true)
            }
            init(eglContext, null)
            setMirror(mirror)
            setEnableHardwareScaler(true)
            setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
            rendererRef = this
          }
        },
        update = { view ->
          view.setMirror(mirror)
        },
        onRelease = { view ->
          rendererRef = null
          runCatching { videoTrack.removeSink(view) }
          runCatching { view.clearImage() }
          runCatching { view.release() }
        },
      )
    }
  }
  ```
- در `ActiveCallScreen`:
  - برای ویدیوی ریموت تمام‌صفحه (`firstRemoteVideoTrack`): `isOverlay = false, mirror = false`.
  - برای پنجره‌ی PiP دوربین خود کاربر (`localVideoTrack` روی ویدیوی ریموت): **`isOverlay = true`**, `mirror = callState.isFrontCamera`.
  - اگر دوربین خود کاربر تمام‌صفحه بود (هنوز ریموت ویدیو نیامده): `isOverlay = false`, `mirror = callState.isFrontCamera`.
  - در `CallParticipantRow` / گرید ویدیویی گروهی: هر `WebRtcVideoView` داخل `key(participant.userId, videoTrack.id())` قرار بگیرد تا هیچ رندری با رندر کاربر دیگر قاطی نشود.

#### ۱.۲ اصلاح `CardinalCallManager.kt`
1. **حذف Race Condition در `enterCallSession` (حوالی خطوط 520–530):**
   - `enterCallSession` را `suspend` نگه دار (یا داخل همان coroutine):
     ```kotlin
     if (effectiveVideo) {
       withContext(Dispatchers.Main) {
         startLocalVideoCapture()
       }
     }
     updateCallServiceNotification()
     syncPeerConnections(joinedParticipants, detail.chatType, canSpeak)
     ```
   - به این ترتیب قبل از ساخته شدن حتی یک `PeerConnection` یا ارسال اولین `Offer`، هم `cameraCapturer` در حال استریم زنده است و هم `localVideoTrack` غیر-`null` و فعال است!
2. **اصلاح `startLocalVideoCapture()` (حوالی خطوط 590–645):**
   - اگر `localVideoTrack != null && cameraCapturer != null` بود، دوباره کپچر نسازد (فقط `localVideoTrack?.setEnabled(true)` کند و `videoVersion` را افزایش دهد).
   - از `Camera2Enumerator(appContext)` استفاده کن و اگر `Camera2Enumerator.isSupported(appContext)` برابر `false` بود یا دوربین پیدا نکرد، Fallback به `Camera1Enumerator(true)` داشته باش.
   - حتماً `videoSource = f.createVideoSource(capturer.isScreencast)` و `capturer.startCapture(640, 480, 24)` را با `SurfaceTextureHelper.create("CardinalCaptureThread", eglBaseInstance!!.eglBaseContext)` راه‌اندازی کن (رزولوشن 640×480 @ 24fps روی تمام گوشی‌های اندروید ضعیف و قوی و مرورگرهای وب بدون فریز و بدون اشباع پهنای باند کار می‌کند).
   - پس از ساخت `localVideoTrack`: `localVideoTrack?.setEnabled(true)` و `_state.update { it.copy(isVideoEnabled = true, remoteVideoTracksVersion = it.remoteVideoTracksVersion + 1) }`.
3. **افزودن `pendingRenegotiate = ConcurrentHashMap<Long, Boolean>()`:**
   - در `createAndSendOffer(peerId, pc, iceRestart)`: اگر `makingOffer[peerId] == true || pc.signalingState() != PeerConnection.SignalingState.STABLE` بود، **`pendingRenegotiate[peerId] = true`** ست کن و `return` کن.
   - در `PeerConnection.Observer.onSignalingChange(newState)`: هرگاه `newState == PeerConnection.SignalingState.STABLE` شد و `pendingRenegotiate.remove(peerId) == true` بود، با یک `scope.launch { delay(50); peerConnections[peerId]?.let { createAndSendOffer(peerId, it, false) } }` مذاکره مجدد را مطمئن اجرا کن!
   - در `closePeer(peerId)` و `cleanupLocalCallState()`: حتماً `pendingRenegotiate.remove(peerId)` / `pendingRenegotiate.clear()` انجام شود.
4. **تقویت دریافت ویدیوی ریموت در `onAddTrack` و `onTrack` (`PeerConnection.Observer`):**
   - هر دو callback `onAddTrack(rtpReceiver, mediaStreams)` و `onTrack(transceiver)` را هندل کن:
     ```kotlin
     override fun onTrack(transceiver: RtpTransceiver?) {
       val track = transceiver?.receiver?.track()
       if (track is VideoTrack) {
         track.setEnabled(true)
         val prev = remoteVideoTracks[peerId]
         if (prev?.id() != track.id()) {
           remoteVideoTracks[peerId] = track
           _state.update { it.copy(remoteVideoTracksVersion = it.remoteVideoTracksVersion + 1) }
         }
       }
     }
     ```
   - به این ترتیب حتی در Unified Plan (وقتی طرف مقابل وب Chrome هست و `mediaStreams` خالی می‌فرستد یا فقط از طریق transceiver ویدیو اضافه می‌شود)، `VideoTrack` طرف مقابل بلافاصله دریافت، فعال و رندر می‌شود!
5. **اطمینان از ارسال `is_video_on` و هماهنگی هنگام `toggleVideo()`:**
   - وقتی کاربر در حین تماس دوربین را روشن/خاموش می‌کند: روی transceiver ویدیو، `direction` را هنگام روشن شدن `SEND_RECV` + `sender.setTrack(localVideoTrack, false)` و هنگام خاموش شدن `RECV_ONLY` + `sender.setTrack(null, false)` قرار بده و سپس `renegotiateAllPeers()` + `repo.updateCallState(callId, isVideoOn = enabled)` را صدا بزن.

---

## محور ۲: دسترسی جدید مدیریت تماس صوتی/تصویری (`can_manage_voice_chats`) + اخراج کاربر از وویس کال در گروه و کانال

سرور PHP `v3.9.0` موارد زیر را اضافه و اجباری کرده است:
- کلید جدید ادمین: **`"can_manage_voice_chats"`** (کلید دوازدهم در `ADMIN_PERMISSION_KEYS`).
- فقط **مالک (`owner`)** یا **ادمینی که مالک صراحتاً `can_manage_voice_chats = true` به او داده** می‌تواند:
  1. در گروه یا کانال یک تماس صوتی/تصویری جدید **ایجاد** کند (`POST /chats/{id}/calls` وقتی تماسی فعال نیست).
  2. تماس را **کامل برای همه ببندد** (`POST /calls/{id}/leave` با `end_for_all = true`).
  3. شرکت‌کنندگان را **مدیریت** کند (اجازه صحبت، بستن میکروفون، قطع دوربین).
  4. کاربری را از وویس کال **اخراج (Kick)** کند (`POST /calls/{id}/kick` با `{ "target_user_id": uid, "user_id": uid }`).
- کاربر اخراج‌شده در پاسخ `GET /calls/{id}/poll` فیلدهای `my_state = "kicked"` و `is_kicked = true` دریافت می‌کند و تا پایان آن تماس نمی‌تواند دوباره وارد شود (`403 CALL_KICKED`).

### تغییرات الزامی در اندروید
1. **`ApiModels.kt`:**
   - به `ChatConstants.ADMIN_PERMISSION_KEYS` (خط 69) کلید **`"can_manage_voice_chats"`** را اضافه کن.
   - به `CallDetailDto` و `CallPollResponseDto` فیلدهای زیر را اضافه کن (با مقدار پیش‌فرض ایمن):
     ```kotlin
     @Json(name = "can_manage") val canManage: Boolean = false,
     @Json(name = "my_state") val myState: String? = null,
     @Json(name = "is_kicked") val isKicked: Boolean = false,
     ```
   - به `CallParticipantDto` در صورت نبود، فیلد `@Json(name = "chat_role") val chatRole: String = "member"` اضافه شود تا دکمه اخراج/بستن صدا روی `owner` نمایش داده نشود.
   - DTO جدید درخواست اخراج:
     ```kotlin
     @JsonClass(generateAdapter = true)
     data class KickCallParticipantRequest(
       @Json(name = "target_user_id") val targetUserId: Long,
       @Json(name = "user_id") val userId: Long = targetUserId,
     )
     ```
2. **`CardinalApiService.kt` و `CardinalRepository.kt`:**
   - در `CardinalApiService`:
     ```kotlin
     @POST("calls/{id}/kick")
     suspend fun kickCallParticipant(
       @Path("id") callId: Long,
       @Body body: KickCallParticipantRequest,
     ): Response<ApiEnvelope<CallActionResponseDto>>
     ```
   - در `CardinalRepository`: متد `suspend fun kickCallParticipant(callId: Long, targetUserId: Long): ApiResult<CallActionResponseDto>`.
3. **`ChatInfoScreen.kt` (پنل دسترسی‌های ادمین):**
   - در لیست سوییچ‌های ویرایش دسترسی ادمین (جایی که `can_promote_members`, `can_restrict_members` و بقیه کلیدهای `ADMIN_PERMISSION_KEYS` رندر می‌شوند)، ردیف دوازدهم را اضافه کن:
     - کلید: `"can_manage_voice_chats"`
     - عنوان: **"مدیریت تماس صوتی و تصویری"**
     - توضیح: **"ایجاد، مدیریت، بستن کامل و اخراج اعضا از تماس گروه/کانال"**
     - پیش‌فرض برای ادمین جدید: `false` (فقط در صورت فعال‌کردن توسط مالک یا ادمین دارای حق ارتقا با همین دسترسی فعال شود).
4. **`ChatDetailScreen.kt` (دکمه شروع تماس در هدر گروه و کانال):**
   - محاسبه دسترسی:
     ```kotlin
     val canManageVoiceChats =
       chatObj.myRole == "owner" ||
         (chatObj.myRole == "admin" && chatObj.myPermissions?.get("can_manage_voice_chats") == true)
     ```
   - برای `chatObj.type == "group" || chatObj.type == "channel"`:
     - دکمه تماس در هدر چت **فقط** زمانی نمایش داده شود که **`activeCallHere != null || canManageVoiceChats`** باشد! (اعضای عادی و ادمین‌های فاقد این دسترسی نمی‌توانند تماس جدید ایجاد کنند، اما وقتی تماس زنده برقرار است دکمه/بنر «پیوستن» را می‌بینند).
5. **`CardinalCallManager.kt` و `CardinalCallOverlays.kt`:**
   - در `CallUiState`: مقدار `isAdmin` / `canManage` فقط از `detail.canManage || detail.isAdmin` (برگشتی از سرور) ست شود — نه از روی `initiatorId` یا نقش خام!
   - متد جدید در `CardinalCallManager`:
     ```kotlin
     fun kickParticipant(targetUserId: Long) {
       val callId = _state.value.callId ?: return
       if (!_state.value.isAdmin) return
       scope.launch {
         when (val res = repo.kickCallParticipant(callId, targetUserId)) {
           is ApiResult.Success -> {
             closePeer(targetUserId)
             res.data.call?.let { detail ->
               _state.update { it.copy(participants = detail.participants.onlyJoined()) }
             }
           }
           is ApiResult.Error -> _state.update { it.copy(errorMessage = res.message) }
         }
       }
     }
     ```
   - در `pollLoop()` در `CardinalCallManager.kt`:
     - به محض اینکه در پاسخ `pollCall` مقدار **`poll.isKicked || poll.myState == "kicked" || poll.call?.isKicked == true || poll.call?.myState == "kicked"`** برابر `true` بود:
       - فوراً `cleanupCallState(statusBanner = "شما توسط مدیر از این تماس حذف شدید.")` را صدا بزن (بستن دوربین، میکروفون، PeerConnection ها و Foreground Service) و یک Toast/پیام واضح به کاربر نشان بده!
   - در `CardinalCallOverlays.kt` (`CallParticipantRow` در نمای تماس گروهی/کانال):
     - وقتی `callState.isAdmin` (`canManage`) برابر `true` است و ردیف مربوط به خود کاربر نیست و `participant.chatRole != "owner"` است:
       - دکمه‌ی **اجازه صحبت / بستن صدا** (`onSetCanSpeak`) برای هر دو گروه و کانال در دسترس باشد.
       - دکمه‌ی قرمز **«اخراج»** (آیکون `Icons.Rounded.PersonRemove` یا `Icons.Rounded.Block` با رنگ `BannedRed` و تایید کوتاه `AlertDialog`) نمایش داده شود که `onKickParticipant(participant.userId)` را صدا بزند!
     - دکمه‌ی **«پایان تماس برای همه»** (`endForAll = true`) فقط وقتی `callState.isAdmin` (`canManage`) برابر `true` باشد نمایش داده شود.

---

## محور ۳: افزایش محسوس سرعت کل برنامه روی گوشی‌های ضعیف (Cold Start، باز کردن چت، و اسکرول ۶۰ فریم)

### گلوگاه‌های واقعی کشف‌شده در کامیت `33b1d50`
1. **Cold Start سنگین روی Main Thread در `CardinalApplication.onCreate()` (خطوط 72–88):**
   - `CardinalDownloadManager(this)` در بلوک `init` خود **مستقیماً روی Main Thread** متد `hydrateIndexFromDisk()` را اجرا می‌کند که `downloads_index.json` را از دیسک می‌خواند، JSON Parse می‌کند و روی تمام فایل‌های دانلودشده `File.exists()` / `length()` می‌زند!
   - همزمان در `onCreate()` هفت سرویس سنگین (`CardinalRepository`, `CardinalSyncEngine`, `PomfUploadService`, `CardinalDownloadManager`, `VoicePlayerManager`, `CardinalGifRepository`, `CardinalCallManager`) ساخته می‌شوند و ۴ تا `OkHttpClient` مجزا (هرکدام با ThreadPool و SSLContext جدا) روی Main Thread ساخته می‌شوند!
2. **لگ موقع باز شدن گفت‌وگو (`ChatDetailScreen.kt` خطوط 201–315):**
   - در ریشه‌ی `ChatDetailScreen` بیش از ۱۲ تا `collectAsStateWithLifecycle()` همزمان اجرا می‌شوند؛ از جمله:
     - `activeDownloadTasks` (در حال دانلود، هر ۵۰ میلی‌ثانیه کل صفحه چت را recompose می‌کند!)
     - `callUiState` (هنگام تماس هر ۱ ثانیه با `durationSec` کل صفحه چت را recompose می‌کند!)
     - `savedGifsList` و `recentEmojis` (حتی وقتی پنل اموجی/گیف بسته است!)
   - همچنین هنگام شروع انیمیشن Navigation ورود به چت، همزمان Room Query، JSON deserialization و درخواست‌های غیرفوری (`scheduled`, `contacts`, `chatInfo`) روی فریم‌های اول می‌ریزند.
3. **باقی‌ماندن تیک/گیر خفیف در اسکرول (`HomeScreen.kt` و `ChatDetailScreen.kt`):**
   - `LazyColumn` پیام‌ها فاقد `contentType` دقیق برای بازیافت گره‌های Compose است و برخی محاسبات (مثل فرمت زمان و regex/RichText) و همچنین `activeDownloadTasks` باعث recomposition های اضافی هنگام اسکرول می‌شوند.

### تغییرات الزامی
1. **شتاب‌دهی به Cold Start (`CardinalApplication.kt` + `CardinalDownloadManager.kt` + `CardinalGifRepository.kt` + `NetworkModule.kt`):**
   - در **`CardinalDownloadManager`**:
     - `hydrateIndexFromDisk()` را از `init` حذف کن! به جای آن در یک coroutine روی `Dispatchers.IO` (`scope.launch(Dispatchers.IO) { ensureHydrated() }`) به‌صورت تنبل و ناهمزمان اجرا شود (و متدهای `getDownloadedRecord` / `startDownload` در صورت نیاز از یک lock سریع و غیربلاک‌کننده روی Main Thread استفاده کنند).
     - `mkdirs()` پوشه‌های دسته‌بندی هم داخل همان بلوک `Dispatchers.IO` انجام شود، نه در `init` روی Main Thread!
   - در **`CardinalGifRepository`**:
     - اگر در `init` فایل دیسک می‌خواند، کاملاً به `Dispatchers.IO` منتقل شود.
   - در **`CardinalApplication.kt`**:
     - یک `sharedOkHttpClient: OkHttpClient` پایه بساز و برای `NetworkModule`، `Coil`، `CardinalDownloadManager`، `PomfUploadService` و `Media3 ExoPlayer` با `.newBuilder()` از همان `ConnectionPool` و `SSLContext` اشتراکی استفاده کن!
     - سرویس‌های غیرضروری در فریم اول (`pomfUploadService`, `voicePlayerManager`, `gifRepository`, `callManager`) را با `by lazy(LazyThreadSafetyMode.SYNCHRONIZED)` تنبل‌سازی کن (و listener تماسِ `syncEngine` را طوری متصل کن که فقط وقتی تماس ورودی/فعال از سینک آمد `callManager` را مقداردهی کند!).
     - در `CardinalApplication.onCreate()` روی Main Thread فقط سبک‌ترین کارهای ضروری انجام شود و باقی warmup ها (مثل Room pre-open، retention policy دانلودها، notification channels) در `appScope.launch(Dispatchers.IO)` اجرا شوند.
2. **باز شدن آنی گفت‌وگو بدون گیر (`ChatDetailScreen.kt` + `ChatViewModel.kt`):**
   - در **`ChatDetailScreen.kt`**:
     - `callUiState` را در ریشه‌ی `ChatDetailScreen` به کل `callManager.state` وصل نکن! به جای آن فقط تماس فعال همین چت را جدا کن:
       ```kotlin
       val activeCallInThisChat by remember(effectiveChatId) {
         callManager.state.map { it.activeChatCalls[effectiveChatId] }.distinctUntilChanged()
       }.collectAsStateWithLifecycle(initialValue = null)
       ```
     - **`activeDownloadTasks`** را کاملاً از ریشه‌ی `ChatDetailScreen` حذف کن و به داخل هر کارت مدیا (`MediaMessageContent` در `CardinalComponents.kt`) منتقل کن تا فقط برای همان `safeMediaUrl` سابسکرایب شود:
       ```kotlin
       val taskState by remember(safeMediaUrl) {
         downloadManager.activeTasksFlow.map { it[safeMediaUrl] }.distinctUntilChanged()
       }.collectAsStateWithLifecycle(initialValue = null)
       ```
     - **`downloadRecordsList`** را هم به جای collect کردن کل لیست در ریشه‌ی `ChatDetailScreen`، در هر کارت مدیا فقط برای `safeMediaUrl` با `map { downloadManager.findByUrlFast(safeMediaUrl) }` یا `recordsByUrlFlow` ایزوله کن!
     - **`savedGifsList` و `recentEmojis`** را فقط درون شاخه‌ی `if (showEmojiTray)` collect کن!
   - در **`ChatViewModel.kt`**:
     - هنگام ورود به چت، اول از `memoryMessagesCache` فوری (۰ میلی‌ثانیه) نمایش بده؛ لود اولیه Room DB را به آخرین `35` پیام محدود کن تا فریم اول در کمتر از 16ms کشیده شود، و کارهای غیرفوری (مثل بارگذاری `scheduledMessages`، `contacts`، و سینک جزئیات ثانویه) را بعد از `delay(180)` (پس از پایان انیمیشن باز شدن چت) اجرا کن!
     - در `MainActivity.kt` (`NavHost`): مدت انیمیشن ورود به چت را روی گوشی‌های `isLowRamProfile` کوتاه‌تر و سبک‌تر کن (`160ms` یا Fade سبک بدون Slide سنگین).
3. **اسکرول ۶۰ فریم روان در `ChatDetailScreen.kt` و `HomeScreen.kt`:**
   - در `LazyColumn` پیام‌های `ChatDetailScreen`:
     - حتماً `contentType` دقیق بگذار:
       ```kotlin
       contentType = { item ->
         when (item) {
           is ChatTimelineItem.DateHeader -> "date"
           is ChatTimelineItem.UnreadDivider -> "unread"
           is ChatTimelineItem.MessageItem -> {
             val dir = if (item.isMine) "out" else "in"
             val kind = item.message.messageType
             "${dir}_${kind}"
           }
         }
       }
       ```
     - تمام `animateContentSize()` های احتمالی داخل آیتم‌های `LazyColumn` را حذف کن!
     - فرمت‌کردن ساعت پیام (`Formatters.formatMessageTime`) و پردازش لینک/منشن (`RichMessageText`) را با `remember(msg.id, msg.editedAt, msg.body)` کش کن.
   - در `HomeScreen.kt`:
     - `contentType = { it.type }` را به `LazyColumn` لیست چت‌ها اضافه کن و آواتارهای لیست چت را با سایز دقیق پیکسلی (`Size(px, px)`) به Coil بده تا Bitmap اضافه دیکد نشود.
     - سطرهای چت را در یک Composable مجزا با پارامترهای `@Immutable` (نه پاس دادن کل `rowMeta` map به هر ردیف؛ فقط `isOnline: Boolean` و `typingText: String?` مربوط به همان چت!) ایزوله کن تا آنلاین/آفلاین شدن یک کاربر فقط **همان یک ردیف** را recompose کند نه کل لیست چت‌ها!

---

## محور ۴: رفع بازنشدن ویدیوهای دانلودشده + پخش استریم آنلاین با قابلیت Seek به وسط ویدیو همزمان با دانلود (AndroidX Media3 ExoPlayer)

### ریشه‌ی مشکل در کامیت `33b1d50`
- در `CardinalComponents.kt` خط 2874 (`CardinalVideoPlayerDialog`) از ویجت قدیمی **`android.widget.VideoView`** (مربوط به سال ۲۰۱۲) با `Uri.fromFile(localFile)` و بدون `OnErrorListener` استفاده شده است:
  - روی بسیاری از گوشی‌های اندروید با فایل‌های MKV / MOV / WebM / HEVC / H.264 High10 یا فایل‌های دارای مسیر/نام فارسی، صفحه سیاه می‌شود یا اصلاً باز نمی‌شود.
  - همچنین در خط 2254 روی کلیک ویدیو، کاربر مجبور است منتظر دانلود ۱۰۰٪ فایل بماند و هیچ قابلیت **Streaming + Seek به وسط ویدیو حین دانلود** وجود ندارد.

### تغییرات الزامی
1. **افزودن کتابخانه‌های AndroidX Media3 به `app/build.gradle.kts`:**
   ```kotlin
   implementation("androidx.media3:media3-exoplayer:1.5.1")
   implementation("androidx.media3:media3-ui:1.5.1")
   implementation("androidx.media3:media3-datasource-okhttp:1.5.1")
   ```
   *(و در `proguard-rules.pro` قواعد استاندارد نگه‌داری Media3 در release build با `isMinifyEnabled = true` را اضافه کن!)*
2. **ساخت `CardinalVideoCache.kt` (در `com.example.data.media`) — موتور استریم و کش Seekable (مثل تلگرام!):**
   - یک Singleton تمیز روی `SimpleCache` (مسیر `File(context.cacheDir, "cardinal_video_stream_cache")`، ظرفیت `180 MB` در گوشی عادی و `90 MB` در `isLowRamProfile` با `LeastRecentlyUsedCacheEvictor` + `StandaloneDatabaseProvider`).
   - ساخت `CacheDataSource.Factory`:
     - `upstreamDataSourceFactory`: `OkHttpDataSource.Factory(sharedOkHttpClient)` با هدر `User-Agent` استاندارد و پشتیبانی کامل از **HTTP `Range: bytes=...`** (سرورهای فایل مانند `pomf.lain.la` از `Accept-Ranges: bytes` پشتیبانی می‌کنند).
     - `cacheReadDataSourceFactory`: `FileDataSource.Factory()` (برای خواندن فوری بخش‌های کش‌شده).
     - `flags`: `CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR` (تا اگر کش مشکلی داشت پخش هرگز متوقف نشود).
   - برای فایل‌های **محلیِ دانلودشده (`localFile != null && localFile.exists() && localFile.length() > 0`)**: مستقیماً با `DefaultDataSource.Factory` و `Uri.fromFile(localFile)` (و پشتیبانی از `FileProvider` در صورت نیاز) توسط `ExoPlayer` پخش می‌شود — ExoPlayer با دمکسر داخلی FFmpeg/Media3 خود تقریباً تمام کانتینرها (`mp4`, `mkv`, `webm`, `mov`, `m4v`, `3gp`, `ts`) را بدون هیچ مشکل نام فارسی یا `FileUriExposedException` باز و پخش می‌کند!
   - همچنین یک تابع پاکسازی `clearStreamCache()` به `CardinalVideoCache` اضافه کن و آن را به دکمه‌ی «پاکسازی کش» در تنظیمات حافظه متصل کن!
3. **بازنویسی کامل `CardinalVideoPlayerDialog` (در `CardinalComponents.kt` یا فایل مجزای `CardinalVideoPlayerDialog.kt`) با Media3 `ExoPlayer` + `PlayerView`:**
   - ورودی‌های جدید:
     - `localFile: File?`
     - `streamUrl: String`
     - `title: String`
     - `downloadState: DownloadState` (برای نمایش درصد دانلود همزمان در نوار بالایی پلیر!)
     - `isDownloaded: Boolean`
     - `onStartDownload: () -> Unit` (دانلود کامل فایل در پس‌زمینه همزمان با تماشا!)
     - `onCancelDownload: () -> Unit`
     - `onSaveToGallery: (() -> Unit)?`
     - `onOpenExternal: () -> Unit`
     - `onDismiss: () -> Unit`
   - رفتار هوشمند **استریم + Seek به وسط ویدیو همزمان با دانلود**:
     - اگر `localFile != null && localFile.exists() && localFile.length() > 0`: پخش فوری از فایل محلی بدون مصرف اینترنت اضافه!
     - اگر فایل هنوز دانلود نشده یا در حال دانلود است:
       - **پخش فوری از طریق `CacheDataSource` + `OkHttpDataSource`** آغاز می‌شود! کاربر بلافاصله می‌تواند نوار زمان (`SeekBar`) را به **وسط یا هر نقطه دلخواه ویدیو** ببرد؛ Media3 بلافاصله درخواست `HTTP Range` برای همان نقطه می‌فرستد، بافر می‌کند و **فوری از همان ثانیه پخش می‌کند**، در حالی که اگر کاربر بخواهد یا دانلود پس‌زمینه فعال باشد، `CardinalDownloadManager` همزمان فایل کامل را بدون قطع پخش دانلود می‌کند!
       - به محض کامل شدن دانلود پس‌زمینه (`isDownloaded == true`)، دکمه‌ی «ذخیره در گالری» در نوار بالای پلیر فعال می‌شود (بدون اینکه وسط دیدن ویدیو پخش را ری‌استارت کند).
   - مدیریت خطا و UX حرفه‌ای:
     - نشانگر بافرینگ (`CircularProgressIndicator`) هنگام `Player.STATE_BUFFERING`.
     - نمایش خطای خوانای فارسی در `Player.Listener.onPlayerError(error)` همراه با دو دکمه: **«تلاش مجدد»** و **«باز کردن با پخش‌کننده گوشی»** (`onOpenExternal` از طریق `FileProvider.getUriForFile` با `FLAG_GRANT_READ_URI_PERMISSION`) تا هیچ ویدیویی هرگز کاربر را با صفحه سیاه تنها نگذارد!
     - کنترل‌های مدرن پلیر: دکمه سرعت پخش (`0.5x / 1x / 1.5x / 2x`)، دکمه Mute/Unmute، دکمه تمام‌صفحه/چرخش، و جلوگیری از خاموش شدن صفحه هنگام پخش (`keepScreenOn = true`).
     - آزادسازی کامل منابع در `DisposableEffect { onDispose { player.release() } }`.
4. **بهبود UX کارت ویدیو در `CardinalComponents.kt` (خطوط 2245–2270 و 2568):**
   - وقتی روی ویدیوی **دانلودنشده** کلیک می‌شود:
     - به جای منتظر ماندن تا پایان کل دانلود، **هم‌زمان** پلیر استریم (`showVideoPlayer = true`) باز شود تا کاربر بتواند فوری ویدیو را تماشا و به وسط آن Seek کند، **و** دکمه‌ی کوچک دانلود روی کارت ویدیو (یا داخل نوار بالای پلیر) امکان دانلود کامل به حافظه را همزمان فراهم کند!
   - وقتی روی ویدیوی **دانلودشده** کلیک می‌شود:
     - اول چک کن `localFile.exists() && localFile.length() > 1024L`؛ اگر فایل خراب یا ۰ بایت بود، رکورد خراب را پاک کرده و خودکار به حالت استریم/دانلود مجدد برگردد (این مشکل ویدیوهایی را هم که نیمه‌کاره دانلود شده بودند و باز نمی‌شدند ۱۰۰٪ حل می‌کند!).
   - در `CardinalDownloadManager.kt`: هنگام دانلود فایل، ابتدا در یک فایل موقت `*.part` بنویس و فقط پس از اتمام کامل (`bytesRead == contentLength` یا EOF موفق) آن را با `renameTo(finalFile)` به فایل نهایی تبدیل کن و در ایندکس ثبت کن تا هرگز فایل ناقص/خراب به‌عنوان «دانلودشده» ثبت نشود!

---

## محور ۵: بازطراحی و مرتب‌سازی کامل ساختار صفحه تنظیمات اندروید (`ProfileAndSettingsScreen.kt`)

### مشکل فعلی در کامیت `33b1d50`
- `ProfileAndSettingsScreen.kt` (1,627 خط) تمامی بخش‌ها را پشت هم در یک لیست اسکرول بسیار طولانی و شلوغ ریخته است (اطلاعات حساب + اعلان‌ها + همگام‌سازی + کارت حافظه + تم + استاتوس اموجی + تیک طلایی + والپیپرها + اسلایدر فونت + حذف خودکار + ۶ ردیف حریم خصوصی + نشست‌های فعال + لیست مسدودشدگان + حذف حساب).

### ساختار جدید و مدرن (سبک تلگرام — Hub & Sub-Pages داخلی بدون تغییر Navigation routes)
درون خود `ProfileAndSettingsScreen.kt` یک state ساده‌ی زیرصفحه تعریف کن:
```kotlin
private enum class SettingsSubPage {
  MAIN,
  NOTIFICATIONS,
  APPEARANCE,
  PRIVACY_SECURITY,
  STORAGE_DATA,
}
```
و با `BackHandler(enabled = currentPage != SettingsSubPage.MAIN) { currentPage = SettingsSubPage.MAIN }` و دکمه بازگشت TopBar، بین صفحه‌ی اصلی تنظیمات و ۴ زیرصفحه‌ی اختصاصی با انیمیشن سریع و سبک (`AnimatedContent` با Fade سریع 140ms) جابه‌جا شو:

1. **صفحه اصلی تنظیمات (`SettingsSubPage.MAIN`) — تمیز، خلوت، سریع و حرفه‌ای:**
   - **TopAppBar تمیز:** عنوان «تنظیمات»، دکمه بازگشت، و آیکون‌های سریع «ویرایش پروفایل» و «خروج از حساب».
   - **کارت هدر پروفایل (جمع‌وجور و شیک):**
     - آواتار دایره‌ای بزرگ (قابل کلیک برای مشاهده تمام‌صفحه) + نام + نشان‌های تأیید/طلایی + استاتوس اموجی قابل کلیک.
     - زیرعنوان: `@username • شماره موبایل` (یا «بدون نام کاربری»).
     - نوار دسترسی سریع جمع‌وجور (۲ دکمه تمیز: «ویرایش پروفایل» و «وضعیت اموجی»).
   - **کارت ۱ — اطلاعات حساب کاربری (`حساب کاربری`):**
     - ردیف‌های مرتب و کم‌ارتفاع: شماره موبایل (با کلیک → تغییر شماره)، نام کاربری، بیوگرافی، تاریخ تولد، وضعیت نشان طلایی/آبی (در صورت وجود).
   - **کارت ۲ — بخش‌های اصلی تنظیمات (فهرست دسته‌بندی‌شده با آیکون گرد رنگی، عنوان، زیرعنوانِ وضعیت فعلی، و فلش چپ):**
     1. 🔔 **اعلان‌ها و همگام‌سازی** — زیرعنوان پویا: مثلاً `اعلان فعال • همگام‌سازی پس‌زمینه روشن`
     2. 🎨 **ظاهر و گفت‌وگو** — زیرعنوان پویا: مثلاً `تم تیره • اندازه متن ۱۶ • پس‌زمینه پیش‌فرض`
     3. 🔒 **حریم خصوصی و امنیت** — زیرعنوان پویا: مثلاً `رمز عبور، حریم خصوصی تماس، X نشست فعال، Y مسدودشده`
     4. 💾 **داده، حافظه و دانلودها** — زیرعنوان پویا: مثلاً `فضای مصرفی: XX مگابایت`
   - **کارت ۳ — حساب و نسخه:**
     - ردیف اطلاعات نسخه (`پیام‌رسان کاردینال • نسخه 4.0.0`).
     - ردیف قرمز رنگ «حذف دائم حساب کاربری» (با دیالوگ تایید موجود).

2. **زیرصفحه ۱ — `NOTIFICATIONS` (اعلان‌ها و همگام‌سازی):**
   - وضعیت دسترسی اعلان اندروید + دکمه فعال‌سازی در تنظیمات سیستم.
   - سوئیچ همگام‌سازی پس‌زمینه (`CardinalSyncService`) با توضیح کوتاه و روشن.

3. **زیرصفحه ۲ — `APPEARANCE` (ظاهر و گفت‌وگو):**
   - انتخابگر تم (سیستم / روشن / تیره) با Segmented Buttons تمیز.
   - **کارت پیش‌نمایش زنده حباب پیام** (یک حباب ورودی و یک حباب خروجی روی والپیپر انتخاب‌شده که همزمان با تغییر سایز فونت و والپیپر زنده آپدیت می‌شود!).
   - اسلایدر اندازه فونت پیام‌ها (با نمایش مقدار عددی).
   - شبکه‌ی تمیز انتخاب والپیپر (`CardinalWallpapers.all`).
   - تنظیم حذف خودکار پیش‌فرض پیام‌ها.

4. **زیرصفحه ۳ — `PRIVACY_SECURITY` (حریم خصوصی و امنیت):**
   - بخش اول: **۶ تنظیم حریم خصوصی** (شماره تلفن، آخرین بازدید، تصویر پروفایل، فوروارد، دعوت به گروه/کانال، **تماس صوتی و تصویری**).
   - بخش دوم: **امنیت حساب** (دکمه تغییر رمز عبور، دکمه تغییر شماره تلفن).
   - بخش سوم: **نشست‌های فعال (دستگاه‌ها)** با دکمه «بستن سایر دستگاه‌ها» (فقط هنگام ورود به این زیرصفحه لود/رفرش شود تا صفحه اصلی تنظیمات سریع باشد!).
   - بخش چهارم: **کاربران مسدودشده** با دکمه رفع مسدودیت.

5. **زیرصفحه ۴ — `STORAGE_DATA` (داده، حافظه و دانلودها):**
   - کارت خلاصه گرافیکی حافظه (`DownloadsStorageSummaryCard`) + نمایش حجم **کش استریم ویدیو (`CardinalVideoCache`)** و دکمه «پاکسازی کش استریم و تصاویر».
   - دکمه باز کردن مرورگر فایل‌های دانلودشده و مدیریت دانلودها (شیت‌های موجود بدون حذف).
   - تنظیمات مدت نگهداری خودکار دانلودها.

**نکته بسیار مهم:** تمامی دیالوگ‌ها و شیت‌های موجود (`showEditProfileDialog`, `showChangePasswordDialog`, `showChangePhoneDialog`, `showDeleteAccountDialog`, `showEmojiStatusSheet`, `showDownloadsManagerSheet`, `showDownloadedFilesBrowserSheet`) و تست‌تگ‌ها (`settings_back_button` و غیره) را ۱۰۰٪ حفظ کن تا هیچ ویژگی یا تست قبلی از دست نرود!

---

## چک‌لیست نهایی قبل از تحویل
- [ ] `versionCode = 400` و `versionName = "4.0.0"` در `app/build.gradle.kts`.
- [ ] تماس تصویری Android ↔ Android و Android ↔ Web: تصویر دوربین خود کاربر (PiP) زنده و بدون فریز حرکت می‌کند و تصویر طرف مقابل به‌طور پیوسته نمایش داده می‌شود.
- [ ] در گروه و کانال، کلید `"can_manage_voice_chats"` در پنل ادمین قابل تنظیم است؛ عضو عادی و ادمین بدون این دسترسی دکمه ایجاد تماس جدید نمی‌بیند؛ مدیر دارای دسترسی می‌تواند تماس را ایجاد، ببندد، میکروفون اعضا را کنترل یا کاربر را اخراج کند؛ کاربر اخراج‌شده فوراً از تماس خارج شده و پیام اخراج می‌بیند.
- [ ] Cold Start روی Main Thread هیچ disk I/O سنگین (`hydrateIndexFromDisk`) ندارد؛ باز شدن گفت‌وگو و اسکرول لیست چت و پیام‌ها روان و بدون گیر است.
- [ ] ویدیوی دانلودشده (حتی MKV/MOV/نام فارسی) با Media3 ExoPlayer بدون خطا باز می‌شود؛ ویدیوی دانلودنشده با کلیک فوری استریم می‌شود و کاربر می‌تواند وسط ویدیو Seek کند و همزمان در پس‌زمینه دانلود و ذخیره کند؛ دانلود ناقص هرگز با پسوند نهایی ثبت نمی‌شود (`*.part` → atomic rename).
- [ ] صفحه تنظیمات به ساختار تمیز Hub + ۴ زیرصفحه مرتب شده و هیچ قابلیت قبلی حذف نشده است.
- [ ] پروژه بدون خطای کامپایل (`./gradlew assembleDebug`) بیلد می‌شود.
