# Cardinal Android — v4.2.0 Implementation Prompt (Target Commit: `5cf6c50` / `v4.1.0`)

You are an expert Android (Kotlin + Jetpack Compose + WebRTC + Media3/ExoPlayer + OkHttp) engineer working on the **Cardinal Messenger** Android repository (`https://github.com/mhmdrdapaydar324-bit/apk`, base commit `5cf6c50`, currently `versionCode = 410`, `versionName = "4.1.0"`).

Your mission is to deliver **v4.2.0** (`versionCode = 420`, `versionName = "4.2.0"`) fixing **three specific production issues** diagnosed directly on commit `5cf6c50`, **without introducing regressions** to any existing feature (WebRTC audio/video calling, group/channel calls, aspect-ratio fit/fill toggle, ExoPlayer caching, HTML video wrapper support, Room offline cache, swipe-reply, swipe-back, badges/themes, or RTL Persian UI).

---

## Global Rules & Build Requirements

1. **Bump app version** in `app/build.gradle.kts`:
   - `versionCode = 420`
   - `versionName = "4.2.0"`
2. **Keep every existing feature working** — especially:
   - The Fit/Fill toggle button (`call_video_scale_toggle`) in `ActiveCallScreen`.
   - PiP local camera preview overlay during video calls.
   - HTML wrapper video URL extraction (`<video><source src="..."></video>`) in both streaming and downloading.
   - Partial-file `.part` download resume.
   - All existing `testTag(...)` identifiers.
3. **Verify compilation before finishing**: run `./gradlew :app:compileDebugKotlin` (and `:app:testDebugUnitTest` if unit tests exist) and fix all Kotlin errors/warnings introduced by your changes.

---

## ISSUE 1 — Fix Video Call Black-Frame Flickering (Black ↔ Video ↔ Black ↔ Video)

### Root Causes Confirmed in `5cf6c50`
1. **`CardinalCallOverlays.kt` (`CardinalVideoTextureView`, lines `824–955`)**:
   - Commit `5cf6c50` replaced WebRTC's official `org.webrtc.SurfaceViewRenderer` with a custom `CardinalVideoTextureView` (`TextureView` + `EglRenderer("CardinalTexVideo")`).
   - On mobile GPUs (Mali / Adreno / PowerVR), `TextureView` renders inside Android's HWUI Compose compositor. Whenever Compose redraws the HUD overlay (which happens **every 1 second** when `callState.durationSec` ticks in `ActiveCallScreen` line `324`) concurrently with `EglRenderer` calling `swapBuffers()` on `EglBase.CONFIG_PLAIN`, frames intermittently present as black (`0x000000`) and then return, creating continuous black flickering.
   - In addition, `CardinalVideoTextureView` calls `eglRenderer.createEglSurface(...)` in both `init()` (when `isAvailable`) and `onSurfaceTextureAvailable()`, and calls `mainHandler.post { applyTransform() }` on every WebRTC adaptive resolution change inside `onFrame()`.
2. **`ActiveCallScreen` (`CardinalCallOverlays.kt`, lines `324–545`)**:
   - Reads `callState.durationSec` in the same composable scope that hosts `WebRtcVideoView` (remote fullscreen, group tiles, and local PiP), causing all video `AndroidView` blocks to recompose and invoke `update = { ... }` every single second.
3. **`SafeVideoDecoderFactory` & camera capture (`CardinalCallManager.kt`, lines `677–680`, `1079–1121`)**:
   - Commit `5cf6c50` forces **all** VP8 decoding through `SoftwareVideoDecoderFactory()` on CPU even on devices with stable hardware decoders, causing CPU starvation and frame drops/black frames on mid/low-end phones during simultaneous encode + decode.

### Required Fixes for Issue 1

#### 1.1 Replace `CardinalVideoTextureView` with Official `org.webrtc.SurfaceViewRenderer` in `CardinalCallOverlays.kt`
- **Remove `CardinalVideoTextureView` completely** and restore `org.webrtc.SurfaceViewRenderer` inside `WebRtcVideoView`.
- `SurfaceViewRenderer` renders on an independent SurfaceFlinger / Hardware Composer layer completely decoupled from HWUI/Compose redraws, eliminating HUD-induced black flickering.
- Implement `WebRtcVideoView` cleanly and safely:
  ```kotlin
  @Composable
  fun WebRtcVideoView(
    videoTrack: VideoTrack,
    eglContext: EglBase.Context,
    mirror: Boolean,
    isOverlay: Boolean = false,
    scalingType: RendererCommon.ScalingType = RendererCommon.ScalingType.SCALE_ASPECT_FILL,
    modifier: Modifier = Modifier,
  )
  ```
- Inside `WebRtcVideoView`:
  - Wrap with `key(eglContext, isOverlay)` so the native `SurfaceViewRenderer` is never torn down and recreated while `eglContext` and overlay layer role stay the same.
  - Maintain lightweight holder state (`remember(eglContext, isOverlay)`):
    - `renderer: SurfaceViewRenderer?`
    - `attachedTrack: VideoTrack?`
    - `lastMirror: Boolean?`
    - `lastScalingType: RendererCommon.ScalingType?`
    - `released: Boolean`
  - In `AndroidView(factory = { ctx -> ... })`:
    - Create `SurfaceViewRenderer(ctx)`.
    - Set Z-order strictly:
      - `setZOrderMediaOverlay(isOverlay)`
      - `setZOrderOnTop(false)` (never use `ZOrderOnTop`, so Compose call buttons and PiP stay visible above fullscreen video).
    - If `isOverlay` (PiP preview), optionally apply rounded clipping cleanly via `outlineProvider` + `clipToOutline = true` (guarded with `runCatching`).
    - Call `init(eglContext, null)` once inside `runCatching`.
    - Call `setEnableHardwareScaler(true)`.
    - Call `setScalingType(scalingType)` and `setMirror(mirror)`.
    - Attach `videoTrack.addSink(renderer)` and store in holder.
  - In `AndroidView(update = { renderer -> ... })`:
    - Only update `setMirror(mirror)` if `holder.lastMirror != mirror`.
    - Only update `setScalingType(scalingType)` if `holder.lastScalingType != scalingType` (this preserves the Fit/Fill toggle button smoothly!).
    - Only swap sinks if `holder.attachedTrack !== videoTrack`:
      - **Attach the new sink first or swap immediately WITHOUT calling `renderer.clearImage()`**, so the last valid frame remains on screen during track transitions with zero black flash!
      - Remove sink from the previous track inside `runCatching { prev.removeSink(renderer) }`, then `runCatching { videoTrack.addSink(renderer) }`.
  - In `DisposableEffect(eglContext, isOverlay)` `onDispose` (and `onRelease` of `AndroidView`, guarded by `holder.released` so release runs **exactly once**):
    - Mark `holder.released = true`.
    - Remove sink from `holder.attachedTrack` inside `runCatching`.
    - Call `runCatching { renderer.release() }`.
    - Clear holder references.
- In group call tiles (`CardinalCallOverlays.kt` ~line `395`): wrap each participant's `WebRtcVideoView` with `key(p.userId, eglContext)` so participant state updates (mute/speaking/timer) never recreate the surface.

#### 1.2 Isolate the 1-Second Call Timer from Video Surfaces in `ActiveCallScreen` (`CardinalCallOverlays.kt`)
- Extract the video rendering stage into a dedicated `@Composable private fun CallVideoStage(...)` that takes **only** video-relevant inputs (`isGroupOrChannel`, `firstRemoteVideoTrack`, `localVideoTrack`, `eglBaseContext`, `participants`, `isVideoOn`, `isFrontCamera`, `remoteVideoFill`, `onToggleRemoteVideoFill`, `getRemoteVideoTrack`, `participantOverlayState`) and does **NOT** accept `CallUiState` or `durationSec`.
- Move the `durationSec` timer text into a tiny dedicated `@Composable private fun CallTimerLabel(phase: CallPhase, durationSec: Int, ...)` inside the top HUD bar.
- Verify that ticking `durationSec` every 1 second does **not** recompose `CallVideoStage` or any `WebRtcVideoView`.

#### 1.3 Fix `SafeVideoDecoderFactory` & Low-End Capture Profile in `CardinalCallManager.kt`
- In `SafeVideoDecoderFactory` (`CardinalCallManager.kt:1079–1121`):
  - Stop forcing all VP8 streams onto software-only decoding.
  - Instead, for `VP8` (and non-High-Profile `H264`), use WebRTC's official **`org.webrtc.VideoDecoderFallback(swDecoder, hwDecoder)`** whenever both `hwFactory.createDecoder(codecInfo)` and `swFactory.createDecoder(codecInfo)` succeed!
    - This decodes at full hardware speed with zero CPU stall, and if a buggy OEM hardware decoder throws/returns `FALLBACK_SOFTWARE`, WebRTC seamlessly falls back to libvpx software decoding mid-call without black-frame flickering.
  - Keep filtering out `H264 High Profile` (`profile-level-id` starting with `6400` or `640c`) to avoid green/black corruption on incompatible decoders.
  - In `getSupportedCodecs()`, list `VP8` and `H264` (Baseline/Constrained Baseline) deduplicated cleanly.
- In `startLocalVideoCapture()` (`CardinalCallManager.kt:678`):
  - On `com.example.CardinalApplication.isLowRamProfile`: capture at `480, 360, 20` instead of `640, 480, 24` so low-end encoders do not drop frames or emit blank keyframes under load.
  - On normal devices: keep `640, 480, 24`.

---

## ISSUE 2 — Fix Slow Video Streaming & Downloading Failing with «خطا . تلاش مجدد» (e.g. `https://cdn.imgurl.ir/uploads/x09408_4_5972168431863076965.mp4` & HTML-Wrapped Videos)

### Root Causes Confirmed in `5cf6c50`
1. **Illegal HTTP/2 Hop-by-Hop Header (`RFC 7540 §8.1.2.2`) in Both Streaming AND Downloading**:
   - `CardinalVideoCache.kt` line `41`: `"Connection" to "keep-alive"` in `STREAM_HEADERS`.
   - `CardinalDownloadManager.kt` line `371`: `.header("Connection", "keep-alive")`.
   - Meanwhile `sharedOkHttpClient` (`CardinalApplication.kt:66`) negotiates `Protocol.HTTP_2`. Sending `Connection: keep-alive` over HTTP/2 is a **protocol violation**; strict HTTP/2 servers and CDNs (Nginx / ArvanCloud / Cloudflare / `cdn.imgurl.ir`) reject or abruptly terminate streams with `RST_STREAM (PROTOCOL_ERROR)` or `400`, producing «خطا . تلاش مجدد» after waiting!
2. **Unnecessary 25-Second Pre-Probe in `HtmlVideoUrlResolver` Even on Direct `.mp4` Links + Caching Timeout Failures for 10 Minutes**:
   - `CardinalComponents.kt:2998–3012` runs `HtmlVideoUrlResolver.resolveIfNeeded(rawUrl, ...)` **before ExoPlayer even starts**, even when `rawUrl` already ends in `.mp4` (such as `https://cdn.imgurl.ir/uploads/x09408_4_5972168431863076965.mp4`).
   - `HtmlVideoUrlResolver.kt` uses a `25s` connect/read timeout with `Range: bytes=0-32767`, stalling slow CDNs for up to 25 seconds, and on timeout (`next == null`) line `107` **caches the failed unresolved URL for 10 minutes** in `resolvedCache`!
3. **IPv6 Stall + HTTP/2 Flow-Control Stalls on Slow CDNs + Insufficient Auto-Retry/Fallback**:
   - On Iranian mobile networks, DNS often returns unreachable `AAAA` (IPv6) records first, causing OkHttp to stall 20–30s before falling back to IPv4.
   - Single-stream video Range requests and large file downloads on slow CDNs frequently hit HTTP/2 `STREAM_RESET` / `GOAWAY` / flow-control timeouts, whereas `Protocol.HTTP_1_1` is rock-solid with zero throughput loss for single-file streaming/downloading.

### Required Fixes for Issue 2

#### 2.1 Add Shared `Ipv4FirstDns` and Remove `"Connection": "keep-alive"` Everywhere
- Create a clean reusable `object Ipv4FirstDns : okhttp3.Dns` (e.g., in `com.example.data.media` or inside `CardinalVideoCache.kt` as an `internal object` / top-level `object`) that wraps `Dns.SYSTEM.lookup(hostname)` and sorts all `java.net.Inet4Address` entries **before** `java.net.Inet6Address` entries (preserving IPv6 addresses at the end so IPv6-only networks continue to work).
- **Remove `"Connection" to "keep-alive"` completely** from:
  - `CardinalVideoCache.kt` (`STREAM_HEADERS`)
  - `CardinalDownloadManager.kt` (`reqBuilder`)
  - `HtmlVideoUrlResolver.kt` (verify none exists)
  - Let OkHttp manage keep-alive and connection pooling automatically per protocol.

#### 2.2 Harden `CardinalVideoCache.kt` for Slow CDNs
- Build the dedicated video `OkHttpClient` (used for both cached and direct ExoPlayer DataSources) from `sharedOkHttpClient.newBuilder()` with:
  - `.dns(Ipv4FirstDns)`
  - `.protocols(listOf(Protocol.HTTP_1_1))` (eliminates HTTP/2 `RST_STREAM`/`PROTOCOL_ERROR`/flow-control stalls on slow CDNs like `cdn.imgurl.ir` while keeping full HTTP/1.1 keep-alive connection pooling).
  - `.connectionPool(okhttp3.ConnectionPool(4, 90, TimeUnit.SECONDS))`
  - `.connectTimeout(90, TimeUnit.SECONDS)`
  - `.readTimeout(180, TimeUnit.SECONDS)`
  - `.writeTimeout(90, TimeUnit.SECONDS)`
  - `.callTimeout(0, TimeUnit.SECONDS)`
  - `.retryOnConnectionFailure(true)`
  - `.followRedirects(true)`
  - `.followSslRedirects(true)`
- Expose a helper method `getVideoOkHttpClient(context: Context): OkHttpClient` so `HtmlVideoUrlResolver` and `CardinalVideoPlayerDialog` reuse the same hardened client.
- Support optional extra headers (`referer: String?`, `includeOrigin: Boolean = false`, `stripAcceptEncoding: Boolean = false`) on both `createDataSourceFactory(...)` and `createDirectDataSourceFactory(...)` without ever adding `"Connection"`.
- Upgrade `SlowServerLoadErrorHandlingPolicy`:
  - `minimumLoadableRetryCount = 12`
  - Retry on transient I/O & HTTP errors (`SocketTimeoutException`, `ConnectException`, `UnknownHostException`, `EOFException`, `InterruptedIOException`, OkHttp `StreamResetException`, `HttpDataSource.HttpDataSourceException` except permanent `401`, `403`, `404`, `410`).
  - Backoff schedule: `minOf(8_000L, 800L * errorCount)` (capped at `8s`).

#### 2.3 Fix `HtmlVideoUrlResolver.kt` (No Pre-Probe on Direct Video Extensions + Never Cache Failures)
- Add `fun isDirectVideoUrl(url: String?): Boolean`:
  - Parse path cleanly (strip query `?` and fragment `#`, lowercase) and return `true` if path ends with `.mp4`, `.m4v`, `.webm`, `.mkv`, `.mov`, `.3gp`, `.m3u8`, or `.mpd`.
- In `resolveIfNeeded(rawUrl, baseClient, forceRefresh = false)`:
  - Use `baseClient.newBuilder().dns(Ipv4FirstDns).protocols(listOf(Protocol.HTTP_1_1)).connectTimeout(45, TimeUnit.SECONDS).readTimeout(45, TimeUnit.SECONDS).callTimeout(60, TimeUnit.SECONDS).followRedirects(true).followSslRedirects(true).build()`.
  - **CRITICAL FIX — Never cache network/timeout failures**:
    - Distinguish between:
      1. `ProbeOutcome.DirectMedia(finalUrl)` — server returned valid HTTP 200/206 with non-HTML binary/video payload → safe to cache in `resolvedCache`.
      2. `ProbeOutcome.ExtractedVideo(videoUrl, referer)` — server returned HTML and a direct video URL was extracted (e.g., `<video ...><source src="https://cdn.imgurl.ir/uploads/...mp4" type="video/mp4"></video>`) → safe to cache in `resolvedCache`.
      3. `ProbeOutcome.FailedOrTimeout` — `IOException` / `SocketTimeoutException` / 5xx → **DO NOT write to `resolvedCache`!** Return `ResolvedVideoSource(rawUrl, referer = null, wasHtmlWrapper = false)` so retries can probe again cleanly.
  - Ensure `extractDirectVideoUrl(html, baseUrl)` cleanly handles the exact browser/wrapper format:
    ```html
    <html><head><meta name="viewport" content="width=device-width"></head>
    <body><video controls="" autoplay="" name="media" crossorigin="anonymous">
      <source src="https://cdn.imgurl.ir/uploads/x09408_4_5972168431863076965.mp4" type="video/mp4">
    </video></body></html>
    ```
    as well as `<video src="...">`, `<source ... src='...'>`, `data-src="..."`, protocol-relative `//cdn...`, and relative paths resolved against `baseUrl`.

#### 2.4 Fix `CardinalVideoPlayerDialog` (`CardinalComponents.kt`, lines `2975–3135`)
- **Zero-delay startup for direct video URLs**:
  - When `HtmlVideoUrlResolver.isDirectVideoUrl(rawUrl)` is `true` and `forceHtmlResolve` is `false`:
    - **Skip `HtmlVideoUrlResolver.resolveIfNeeded` completely before ExoPlayer starts!** Start ExoPlayer immediately with `rawUrl`.
  - When `isDirectVideoUrl(rawUrl)` is `false` (unknown/wrapper URL):
    - Run `HtmlVideoUrlResolver.resolveIfNeeded` with `CardinalVideoCache.getVideoOkHttpClient(context)`.
- **Tune `DefaultLoadControl` for fast first-frame playback on slow servers**:
  - `minBufferMs = if (CardinalApplication.isLowRamProfile) 12_000 else 15_000`
  - `maxBufferMs = if (CardinalApplication.isLowRamProfile) 30_000 else 60_000`
  - `bufferForPlaybackMs = 1_200` (start playback quickly once 1.2s is buffered instead of waiting too long on a slow server)
  - `bufferForPlaybackAfterRebufferMs = 2_500`
- **4-Stage Automatic Recovery in `onPlayerError` before showing «خطا . تلاش مجدد»**:
  - Track `lastKnownPositionMs`, `autoRetryCount`, `bypassCache`, `useSelfReferer`, and `htmlFallbackTried`.
  - Check if error cause chain contains `UnrecognizedInputFormatException`, `ParserException`, or an HTML response (meaning a `.mp4`-looking URL actually returned an HTML wrapper page!). If so and `!htmlFallbackTried`:
    - Mark `htmlFallbackTried = true` and trigger `HtmlVideoUrlResolver.resolveIfNeeded(rawUrl, ..., forceRefresh = true)` in a coroutine; if a new direct URL or referer is resolved, restart ExoPlayer automatically with that resolved source without showing an error!
  - Otherwise, for network/timeout/HTTP errors, automatically retry up to **4 times** with incremental backoff (`1200ms`, `2500ms`, `4000ms`, `6000ms`) while keeping the loading indicator visible (do **not** flash «خطا . تلاش مجدد» during auto-recovery!):
    - Attempt 1 (`autoRetryCount == 1`): re-prepare current source at `lastKnownPositionMs` (handles transient connection drops).
    - Attempt 2 (`autoRetryCount == 2`): switch to `bypassCache = true` (`CardinalVideoCache.createDirectDataSourceFactory(...)`) — bypasses `SimpleCache` Range chunking for servers that dislike multiple Range requests.
    - Attempt 3 (`autoRetryCount == 3`): `bypassCache = true` + set `Referer` to `HtmlVideoUrlResolver.originForUrl(activeUrl)` (fixes Iranian CDNs with hotlink protection).
    - Attempt 4 (`autoRetryCount == 4`): `bypassCache = true` + `Referer = null` (retry clean direct stream from `lastKnownPositionMs`).
  - Only after all automatic recovery attempts fail, display the error overlay («خطا در پخش ویدیو» + «تلاش مجدد» button, which resets `autoRetryCount = 0`, `bypassCache = false`, `htmlFallbackTried = false` and increments `retryNonce`).
- **Slow-server UX feedback**:
  - While buffering/resolving for more than `4_000ms`, show a subtle label under the spinner: `"اتصال به سرور کند است، در حال بارگذاری ویدیو..."` so the user knows playback is actively connecting rather than stuck.

#### 2.5 Harden Video & Media Downloads in `CardinalDownloadManager.kt`
- Update `downloadClient` in `CardinalDownloadManager.download(...)` (`CardinalDownloadManager.kt:330–345`):
  - `.dns(Ipv4FirstDns)`
  - `.protocols(listOf(Protocol.HTTP_1_1))`
  - `.connectionPool(okhttp3.ConnectionPool(4, 90, TimeUnit.SECONDS))`
  - `.connectTimeout(90, TimeUnit.SECONDS)`
  - `.readTimeout(180, TimeUnit.SECONDS)`
  - `.writeTimeout(90, TimeUnit.SECONDS)`
  - `.callTimeout(0, TimeUnit.SECONDS)`
  - `.retryOnConnectionFailure(true)`
  - `.followRedirects(true)`
  - `.followSslRedirects(true)`
- **Delete `.header("Connection", "keep-alive")`** (line `371`).
- Increase retry resilience for slow CDNs:
  - `maxAttempts = 6`
  - `retryDelaysMs = longArrayOf(1200L, 2500L, 4000L, 6000L, 8000L)`
  - Preserve `partFile` across `IOException` / `SocketTimeoutException` / `EOFException` / incomplete reads so each retry resumes cleanly from `Range: bytes=<existingLen>-` instead of restarting from byte 0!
  - Handle Range rejection gracefully: if `existingLen > 0L` and server responds with `416`, `400`, or `501`, delete `partFile`, mark `disableRangeForThisDownload = true`, and retry cleanly from byte 0.
  - Handle CDN hotlink `403` gracefully: if `code == 403` and `currentReferer.isNullOrBlank()`, set `currentReferer = HtmlVideoUrlResolver.originForUrl(currentUrl)` and retry once.
  - Keep existing HTML wrapper detection (`HtmlVideoUrlResolver.isHtmlContentType` and `HtmlVideoUrlResolver.looksLikeHtml` + `tryFollowHtmlWrapper`) working seamlessly when downloading HTML-wrapped video links.

---

## ISSUE 3 — Eliminate Low-End Phone Delays (Opening Groups, Exiting/Back from Groups/Channels/Private Chats) & Make Message Scrolling Silky Smooth

### Root Causes Confirmed in `5cf6c50`
1. **Delayed Exit/Back from Groups, Channels, and Private Chats**:
   - **`ChatDetailScreen.kt:275, 544`**: `var isExiting by remember(chatId) { mutableStateOf(false) }` triggers an **entire unnecessary recomposition of `ChatDetailScreen`** on the exact click of the Back button right before `navController.popBackStack()`.
   - **`ChatDetailScreen.kt:600–618` (`DisposableEffect.onDispose`)**: Runs `viewModel.markVisibleUpToRead(...)` and `mainViewModel.clearActiveChatIdIfMatches(effectiveChatId)` synchronously inside `onDispose` on the exact frame `HomeScreen` is trying to re-compose, causing double state emissions and main-thread contention during back navigation.
   - **`MainActivity.kt:630, 682`**: `skipNextPopTransition` is a `mutableStateOf(false)` that gets flipped back inside `LaunchedEffect(skipNextPopTransition)` on `"home"`, forcing a second full recomposition of `HomeScreen` right after returning!
   - **`CardinalApplication.kt:115`**: `isLowRamProfile` only checks `am.isLowRamDevice || am.memoryClass <= 256 || totalGb in 0.1..4.3`, which misses many budget phones with 4–6 GB RAM + weak quad/octa-core CPUs (e.g., Helio G25/G35/G37, Snapdragon 4xx, Samsung A04/A05/A12/A13, Redmi 9/10/12C) running Android 10–12.
   - **`HomeScreen.kt`**: On `popBackStack()`, `HomeScreen` re-composes from scratch; each visible `ChatListRow` re-runs `CardinalAvatar` (which calls `renderAvatarRingBitmap(...)` creating a fresh `Bitmap` + `Canvas` per avatar instance on the Main Thread because `remember` is destroyed when `HomeScreen` was disposed!) and reads `LocalDownloadedHeavyAvatars.current`.
2. **Delayed Opening of Groups (specifically worse than Private Chats)**:
   - **`ChatViewModel.kt:118`**: `prehydratedMessages` loads the entire memory cache (up to 50–80 messages) into frame 0 of `ChatDetailScreen`, so `uniqueMessages`, grouping arrays, and `LazyColumn` process the entire window synchronously during navigation.
   - **Per-bubble Group Overhead (`ChatDetailScreen.kt` + `CardinalComponents.kt:503–630`)**: In groups, almost every message renders `CardinalAvatar` (incoming and outgoing), `SenderName`, and `VerifiedBadgesRow`. Inside `CardinalAvatar`:
     - Line `519` unconditionally reads `LocalDownloadedHeavyAvatars.current` even when `avatarIsHeavy == false`.
     - Line `581` allocates a brand-new `Bitmap` via `renderAvatarRingBitmap(...)` inside per-composable `remember` instead of a global `LruCache`, causing repeated Main-Thread bitmap allocations on every group open and every scroll!
     - `AsyncImage` inside compact avatars does not cap decode dimensions tightly enough or disables crossfade inconsistently on low-end devices.
3. **Message Scrolling Still Slightly Uncomfortable / Micro-Jank**:
   - **Fragmented `LazyColumn` `contentType` (`ChatDetailScreen.kt:2666–2684`)**: `dirOffset (0/100) + replyOffset (0/20) + base (0..11)` creates **40+ distinct contentTypes**, defeating Compose's `SubcomposeLayout` slot reuse pool so scrolling constantly discards and recreates bubble compositions instead of reusing them!
   - **Un-cached Regex Parsing on Main Thread (`CardinalComponents.kt:3896–3906`)**: `buildRichMessageAnnotatedString(...)` only lives in composable `remember(...)`, which is discarded whenever a bubble scrolls off-screen. Scrolling back/forth re-runs all link/mention/hashtag/markdown regexes on the Main Thread!
   - **Heavy Material3 `Surface` inside Every Reaction Chip & Date Pill (`ChatDetailScreen.kt:2705, 5295–5320`)**: Every reaction chip creates a `Surface(onClick = ...)` with elevation/tonal/indication overhead inside a `FlowRow`.
   - **Un-cached `GlassButtonParser.formatPreview(...)`**: Re-runs string/regex parsing in reply previews and chat list rows on every composition.
   - **Touch/Prefetch overhead during vertical fling (`ChatDetailScreen.kt:241, 2530`)**: `LazyListPrefetchStrategy(nestedPrefetchItemCount = 1)` still prefetches during flings on low-end devices, and the swipe-reply `pointerInput` waits full `touchSlop` before yielding vertical scroll events.

### Required Fixes for Issue 3

#### 3.1 Broaden Low-End Detection in `CardinalApplication.kt`
- In `CardinalApplication.onCreate()` (`CardinalApplication.kt:107–117`), keep `isLowRamProfile` true when:
  - `am.isLowRamDevice`
  - OR `am.memoryClass <= 256`
  - OR `totalGb in 0.1..4.3`
  - OR `(Runtime.getRuntime().availableProcessors() <= 4 && totalGb <= 6.5)`
  - OR `(Build.VERSION.SDK_INT <= Build.VERSION_CODES.R && totalGb <= 6.2)`
- This ensures weak-CPU budget phones (A03/A04/A05/A12/A13, Redmi 9A/9C/10A/12C, etc.) receive the zero-jank performance profile.

#### 3.2 Instant Back / Exit from Groups, Channels, and Private Chats (`ChatDetailScreen.kt` + `MainActivity.kt`)
1. **Replace `isExiting` state with non-reactive ref (`ChatDetailScreen.kt:275, 544`)**:
   - Change `var isExiting by remember(chatId) { mutableStateOf(false) }` to `val isExitingRef = remember(chatId) { MutableBooleanRef(false) }`.
   - In `performBack(fromSwipe: Boolean = false)`:
     ```kotlin
     if (isExitingRef.value) return
     isExitingRef.value = true
     if (fromSwipe && onSwipeBackExit != null) {
       onSwipeBackExit()
     } else {
       onBack()
     }
     focusManager.clearFocus(force = false)
     keyboardController?.hide()
     ```
     Trigger `onBack()` **immediately** with zero recomposition of `ChatDetailScreen` before `popBackStack()`!
2. **Defer Non-Critical `onDispose` Work off the Pop Frame (`ChatDetailScreen.kt:600–618`)**:
   - In `DisposableEffect`'s `onDispose`:
     - Clear active chat ID without blocking UI composition.
     - Dispatch `viewModel.markVisibleUpToRead(...)` via a detached coroutine (`mainViewModel.viewModelScope` or repository IO scope) with a tiny `120ms` delay (`delay(120L)`), so it does **not** contend with the exact frame `HomeScreen` is composing on back navigation! (Note: do not rely on `ChatViewModel.viewModelScope` if `ChatViewModel` is being cleared right after pop — pass it through `mainViewModel` or `repo` scope so the read-receipt still reliably completes!)
3. **Eliminate Double `HomeScreen` Recomposition on Back (`MainActivity.kt:630–785`)**:
   - Replace `var skipNextPopTransition by remember { mutableStateOf(false) }` with a plain non-state holder: `val popTransitionFlag = remember { PopTransitionFlag() }` (`private class PopTransitionFlag(var skip: Boolean = false)`).
   - Remove the `LaunchedEffect(skipNextPopTransition)` inside `composable("home")`.
   - In `popEnterTransition` / `popExitTransition`, check `popTransitionFlag.skip || CardinalApplication.isLowRamProfile`. Reset `popTransitionFlag.skip = false` when navigating forward (`onOpenChat`, `onPreviewChat`, `onBack`).
   - On `isLowRamProfile`, ensure all 4 transitions (`enterTransition`, `exitTransition`, `popEnterTransition`, `popExitTransition`) return `EnterTransition.None` / `ExitTransition.None` so `HomeScreen` and `ChatDetailScreen` are never measured/drawn simultaneously.
   - On non-low-end devices, tighten transitions slightly (`110ms`, `FastOutSlowInEasing`) for snappier feel.
4. **Also verify «خروج از گروه / خروج از کانال» (`showLeaveChatDialog` confirmation)**:
   - Make sure tapping confirm immediately dismisses the dialog cleanly and exits back to Home with `performBack()` as soon as the leave API completes without hanging or double-popping.

#### 3.3 Instant First-Frame Group Opening (`ChatViewModel.kt` + `CardinalComponents.kt` + `ChatDetailScreen.kt`)
1. **Cap Frame-0 Pre-Hydrated Messages (`ChatViewModel.kt:118`)**:
   - Limit `prehydratedMessages` on initial constructor state to:
     ```kotlin
     private val prehydratedMessages: List<MessageDto> =
       if (!initialIsPreview && initialChatId > 0L) {
         val initialCap = if (com.example.CardinalApplication.isLowRamProfile) 18 else 30
         repo.getMemoryCachedMessages(initialChatId).take(initialCap)
       } else {
         emptyList()
       }
     ```
   - Frame 0 of a group chat now lays out only the immediately visible bottom window (~18 messages), cutting first-frame composition time drastically, while the Room `observeCachedMessages` collector seamlessly loads the full cached history right after frame 0 renders!
   - Also in `observeCacheAndSync` Step 1 (`ChatViewModel.kt:460`), keep `limit = if (CardinalApplication.isLowRamProfile) 20 else 30` for the first hop.
2. **Global `LruCache` for Avatar Rings + Ultra-Light `CardinalAvatar` (`CardinalComponents.kt:503–630`)**:
   - Add a top-level/process-wide thread-safe cache:
     ```kotlin
     private val avatarRingBitmapCache = android.util.LruCache<String, ImageBitmap>(32)
     ```
     inside `renderAvatarRingBitmap(sizePx, strokePx, ringStyle)` (keyed by `"${ringStyle.name}_${sizePx}_${strokePx.toInt()}"`).
   - Result: `Bitmap.createBitmap` + `Canvas` runs **only 2–4 times in the entire app session** instead of on every group open, every back-to-Home return, and every scroll!
   - **Stop reading `LocalDownloadedHeavyAvatars.current` for non-heavy avatars**:
     - In `CardinalAvatar`: only read `LocalDownloadedHeavyAvatars.current` when `avatarIsHeavy && !resolvedUrl.isNullOrBlank()`. When `avatarIsHeavy == false` (99% of avatars in groups and chat lists), skip the `CompositionLocal` read completely!
   - **Fast `compactListMode` path inside `CardinalAvatar` / `CardinalAvatarInner`**:
     - When `compactListMode == true` and `CardinalApplication.isLowRamProfile`: use flat solid `bgColor` instead of `Brush.linearGradient`, pass explicit pixel size `coil.size.Size(avatarPx, avatarPx)` (capped at `144` px) to `ImageRequest.Builder`, and set `.crossfade(false)` so Coil never allocates oversized bitmaps or runs crossfade animations during group open or scrolling.
3. **Single-Pass Pre-Computation for Message Grouping (`ChatDetailScreen.kt`)**:
   - Compute `dayHeaders`, `firstInGroup`, and `lastInGroup` in a **single O(n) pass** into one `@Immutable` holder (`MessageLayoutMetadata`) remembered on `displayedMessages` instead of multiple separate `remember` loops.
   - Add a process-wide `LruCache<String, String>(256)` in `Formatters` for `formatMessageDayHeader` (if not already cached) and in `GlassButtonParser` for `formatPreview` (`LruCache<String, String>(400)`).

#### 3.4 Butter-Smooth Message Scrolling (`ChatDetailScreen.kt` + `CardinalComponents.kt`)
1. **Consolidate `LazyColumn` `contentType` from 40+ Types to 6 High-Reuse Types (`ChatDetailScreen.kt:2666–2684`)**:
   ```kotlin
   contentType = { _, msg ->
     when (msg.messageType) {
       "system", "deleted" -> 0
       "text" -> 1
       "image", "image_link", "video", "video_link", "gif_link" -> 2
       "audio", "voice", "voice_link" -> 3
       "poll" -> 4
       else -> 5
     }
   }
   ```
   - Do **NOT** multiply by `dirOffset` or `replyOffset` — `MessageBubbleItem` handles both outgoing/incoming and reply quotes cleanly inside the same reusable composition slot. This dramatically increases `LazyColumn` composition reuse during fast scrolling.
2. **Add Global `LruCache` for `buildRichMessageAnnotatedString` (`CardinalComponents.kt:3896–3906`)**:
   - Add a process-wide cache:
     ```kotlin
     private val richTextAnnotatedCache = android.util.LruCache<String, AnnotatedString>(400)
     ```
   - When `text.length <= 2000` and `revealedSpoilers.isEmpty()`, check/store in `richTextAnnotatedCache` using key `"${text.hashCode()}|${text.length}|${textColor.value}|${linkColor.value}|${cleanHighlightUser.orEmpty()}|$text"` (or a compact `data class RichTextCacheKey(val text: String, val baseColor: Long, val linkColor: Long, val highlightUser: String?)` with `LruCache<RichTextCacheKey, AnnotatedString>(400)` — using the `data class` key avoids any hash collision and avoids extra string concatenation!).
   - Scrolling up and down through rich messages with links/mentions/hashtags now hits RAM cache in O(1) with **zero regex work on the Main Thread**.
3. **Replace Heavy Material3 `Surface` in Message Rows (`ChatDetailScreen.kt`)**:
   - In `MessageBubbleItem` reactions (`FlowRow`, ~line `5295`): replace `Surface(onClick = ..., shape = ..., border = ...)` with a lightweight `Row` using `.height(26.dp).clip(ReactionChipShape).background(...).border(...).clickable(onClick = ...)` — removing `CompositionLocalProvider(LocalMinimumInteractiveComponentSize...)` and `Surface` overhead per chip.
   - In `dayLabel` pill (~line `2705`) and jumbo-emoji time pill (~line `5195`): replace `Surface` with a lightweight `Box` using `.background(extColors.datePillBg, PillShape)`.
4. **Optimize `LazyColumn` Prefetch & Vertical Scroll Gesture Fast-Exit (`ChatDetailScreen.kt`)**:
   - In `rememberLazyListState` (`ChatDetailScreen.kt:241`):
     ```kotlin
     LazyListPrefetchStrategy(
       nestedPrefetchItemCount = if (com.example.CardinalApplication.isLowRamProfile) 0 else 2
     )
     ```
   - In the swipe-reply `pointerInput` (`ChatDetailScreen.kt:2530–2555`): exit immediately on vertical scroll intent (`if (abs(dyAccum) > touchSlop * 0.5f && abs(dyAccum) > abs(dxAccum)) break`) so vertical flings don't stay inside the horizontal gesture loop.
   - In `MediaCard` (`CardinalComponents.kt`): verify all inline photo/video thumbnails inside chat bubbles pass an explicit `coil.size.Size` cap (e.g., max `540x540` on `isLowRamProfile`, `720x720` otherwise) and `.crossfade(false)` on `isLowRamProfile` so Coil never decodes full-resolution images mid-scroll.
   - In `HomeScreen.kt`: verify `ChatListRow` uses explicit `contentType = { "chat_row" }` in the `LazyColumn`, preserves `LazyListState` per tab across back navigation via `rememberSaveable(saver = LazyListState.Saver)`, and avoids any redundant `remember(chats)` full-list scans on re-entry when `searchQuery.isEmpty()`.

---

## Verification Checklist (Must All Pass Before Finalizing)

1. `./gradlew :app:compileDebugKotlin` succeeds with 0 errors.
2. **Issue 1 Verification**:
   - `CardinalVideoTextureView` is completely removed; `WebRtcVideoView` uses `org.webrtc.SurfaceViewRenderer` with `setZOrderMediaOverlay(isOverlay)`, `setZOrderOnTop(false)`, `setEnableHardwareScaler(true)`, `setScalingType(scalingType)`, and NO `clearImage()` on track updates.
   - `CallVideoStage` is isolated from `durationSec` so the 1-second timer does not recompose video views.
   - `SafeVideoDecoderFactory` uses `VideoDecoderFallback(sw, hw)` instead of forcing all VP8 to software-only.
   - Low-RAM capture uses `480x360@20fps`.
3. **Issue 2 Verification**:
   - Zero occurrences of `"Connection"` / `"keep-alive"` remain in `CardinalVideoCache.kt`, `CardinalDownloadManager.kt`, or `HtmlVideoUrlResolver.kt`.
   - `Ipv4FirstDns` and `Protocol.HTTP_1_1` are wired into video streaming (`CardinalVideoCache`), video downloads (`CardinalDownloadManager`), and `HtmlVideoUrlResolver`.
   - Direct `.mp4` links (like `https://cdn.imgurl.ir/uploads/x09408_4_5972168431863076965.mp4`) bypass pre-probing and start ExoPlayer immediately; HTML wrappers (`<video><source src="..."></video>`) still resolve automatically both on non-direct URLs and on parser error fallback, and network timeouts are **never** cached in `resolvedCache`.
   - `CardinalVideoPlayerDialog` performs 4-stage automatic recovery before showing «خطا . تلاش مجدد».
   - `CardinalDownloadManager` retries up to 6 times with `.part` Range resume and `90s/180s` timeouts.
4. **Issue 3 Verification**:
   - `isLowRamProfile` covers weak-CPU / Android ≤11 budget phones up to 6.2 GB RAM.
   - `isExitingRef` (`MutableBooleanRef`) replaces `mutableStateOf` in `ChatDetailScreen.performBack()`, `onDispose` read-receipt is deferred off the pop frame, and `PopTransitionFlag` replaces `skipNextPopTransition` state in `MainActivity.kt`.
   - Frame-0 `prehydratedMessages` is capped (`18` low-ram / `30` normal).
   - `avatarRingBitmapCache`, `richTextAnnotatedCache`, and `GlassButtonParser.formatPreview` cache are all process-wide `LruCache` instances.
   - `ChatDetailScreen` `LazyColumn` uses 6 consolidated `contentType` buckets, lightweight reaction chips/date pills (no `Surface`), and `nestedPrefetchItemCount = 0` on low-ram devices.
5. `app/build.gradle.kts` is updated to `versionCode = 420` and `versionName = "4.2.0"`.
