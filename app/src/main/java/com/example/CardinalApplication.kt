package com.example

import android.app.ActivityManager
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.util.Log
import coil.Coil
import coil.EventListener
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.ErrorResult
import coil.request.ImageRequest
import com.example.call.CardinalCallManager
import com.example.data.local.DownloadPreferences
import com.example.data.media.BlurredThumbBitmapCache
import com.example.data.media.CardinalDownloadManager
import com.example.data.media.CardinalGifRepository
import com.example.data.media.PomfUploadService
import com.example.data.media.VoicePlayerManager
import com.example.data.repository.CardinalRepository
import com.example.sync.CardinalSyncEngine
import com.example.ui.components.clearAvatarRingBitmapCache
import com.example.ui.components.clearDataUriBitmapCache
import com.example.ui.components.syncDataUriBitmapCacheLimits
import com.example.ui.components.trimDataUriBitmapCache
import com.example.ui.components.trimRichTextCaches
import com.example.ui.theme.clearWallpaperPatternCache
import com.example.util.CardinalNotificationHelper
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Protocol

class CardinalApplication : Application(), ImageLoaderFactory {
  lateinit var repository: CardinalRepository
    private set

  lateinit var syncEngine: CardinalSyncEngine
    private set

  lateinit var downloadManager: CardinalDownloadManager
    private set

  val sharedOkHttpClient: OkHttpClient by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
    val ultraLite = effectiveUltraLowEnd
    val lowRam = effectiveLowRam
    val dispatcher =
      Dispatcher().apply {
        maxRequests =
          when {
            ultraLite -> 8
            lowRam -> 12
            else -> 24
          }
        maxRequestsPerHost =
          when {
            ultraLite -> 3
            lowRam -> 5
            else -> 10
          }
      }
    val connectionPool =
      when {
        ultraLite -> ConnectionPool(3, 2, TimeUnit.MINUTES)
        lowRam -> ConnectionPool(4, 3, TimeUnit.MINUTES)
        else -> ConnectionPool(5, 5, TimeUnit.MINUTES)
      }
    OkHttpClient.Builder()
      .dispatcher(dispatcher)
      .connectionPool(connectionPool)
      .followRedirects(true)
      .followSslRedirects(true)
      .retryOnConnectionFailure(true)
      .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
      .connectTimeout(25, TimeUnit.SECONDS)
      .readTimeout(30, TimeUnit.SECONDS)
      .addInterceptor { chain ->
        val req =
          chain
            .request()
            .newBuilder()
            .header(
              "User-Agent",
              "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
            )
            .build()
        chain.proceed(req)
      }
      .build()
  }

  val pomfUploadService: PomfUploadService by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
    PomfUploadService()
  }

  val voicePlayerManager: VoicePlayerManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
    VoicePlayerManager(this, downloadManager)
  }

  val gifRepository: CardinalGifRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
    CardinalGifRepository(this)
  }

  val hushyarAiRepository: com.example.ai.data.repository.HushyarAiRepository by
    lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
      com.example.ai.data.repository.HushyarAiRepository(this, appScope)
    }

  private val _callOverlayNeededFlow = MutableStateFlow(false)
  val callOverlayNeededFlow: StateFlow<Boolean> = _callOverlayNeededFlow.asStateFlow()

  private val _downloadPrefsState = MutableStateFlow(DownloadPreferences())
  val downloadPrefsState: StateFlow<DownloadPreferences> = _downloadPrefsState.asStateFlow()

  @Volatile private var callManagerCreated = false
  val callManager: CardinalCallManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
    callManagerCreated = true
    _callOverlayNeededFlow.value = true
    CardinalCallManager(this, repository)
  }

  private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var networkCallback: ConnectivityManager.NetworkCallback? = null

  override fun onCreate() {
    super.onCreate()
    val detectedLow = runCatching {
      val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
      if (am == null) {
        false to false
      } else {
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val totalGb = memInfo.totalMem.toDouble() / (1024.0 * 1024.0 * 1024.0)
        val cores = Runtime.getRuntime().availableProcessors()
        val low =
          am.isLowRamDevice ||
            am.memoryClass <= 256 ||
            totalGb in 0.1..4.3 ||
            Build.VERSION.SDK_INT <= Build.VERSION_CODES.P ||
            (cores <= 4 && totalGb <= 6.5) ||
            (Build.VERSION.SDK_INT <= Build.VERSION_CODES.R && totalGb <= 6.2)
        val ultra =
          am.isLowRamDevice ||
            am.memoryClass <= 192 ||
            totalGb in 0.1..2.6 ||
            (cores <= 4 && totalGb <= 3.5) ||
            (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P && totalGb <= 4.0)
        low to ultra
      }
    }.getOrDefault(false to false)
    isLowRamProfile = detectedLow.first
    isUltraLowEndProfile = detectedLow.second
    ultraLiteModePref =
      runCatching {
        getSharedPreferences(PERF_PREFS_NAME, Context.MODE_PRIVATE)
          .getString(KEY_ULTRA_LITE_MODE, "auto")
          ?.takeIf { it == "on" || it == "off" }
          ?: "auto"
      }.getOrDefault("auto")
    Coil.setImageLoader(this)
    runCatching { com.example.data.anime.OnDeviceAnimeEngine.init(this) }
    runCatching { CardinalNotificationHelper.ensureChannels(this) }
    repository = CardinalRepository(this)
    _downloadPrefsState.value = repository.prefs.readDownloadPreferencesMirror()
    syncEngine = CardinalSyncEngine(repository)
    downloadManager = CardinalDownloadManager(this, sharedOkHttpClient)
    downloadManager.hydrateIfNeeded()
    syncEngine.setCallSyncListener { incoming, activeMap ->
      if (callManagerCreated || incoming != null || activeMap.isNotEmpty()) {
        _callOverlayNeededFlow.value = true
        callManager.onSyncSnapshot(incoming, activeMap)
      }
    }
    registerNetworkCallbackSafely()
    appScope.launch {
      runCatching {
        val dsUltra = repository.prefs.getUltraLiteMode()
        if (dsUltra != ultraLiteModePref) {
          applyUltraLiteModePref(dsUltra)
        }
        val initialPrefs = repository.prefs.downloadPreferencesFlow.first()
        _downloadPrefsState.value = initialPrefs
        repository.prefs.writeDownloadPreferencesMirror(initialPrefs)
        downloadManager.applyRetentionPolicyIfNeeded(initialPrefs.retentionDays)
        repository.prefs.downloadPreferencesFlow.collect { latest ->
          _downloadPrefsState.value = latest
          repository.prefs.writeDownloadPreferencesMirror(latest)
        }
      }
    }
  }

  fun applyUltraLiteModePref(mode: String) {
    val normalized = if (mode == "on" || mode == "off") mode else "auto"
    ultraLiteModePref = normalized
    runCatching {
      getSharedPreferences(PERF_PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_ULTRA_LITE_MODE, normalized)
        .apply()
    }
    if (normalized == "on") {
      clearWallpaperPatternCache()
      clearAvatarRingBitmapCache()
      trimDataUriBitmapCache(aggressive = true)
      BlurredThumbBitmapCache.trim(aggressive = true)
      trimRichTextCaches(aggressive = true)
      com.example.data.anime.OnDeviceAnimeEngine.trimMemoryCaches(aggressive = true)
      if (::repository.isInitialized) repository.trimMemoryCaches(aggressive = true)
      runCatching { Coil.imageLoader(this).memoryCache?.trimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) }
    } else {
      syncDataUriBitmapCacheLimits()
    }
  }

  @Suppress("DEPRECATION")
  override fun onTrimMemory(level: Int) {
    super.onTrimMemory(level)
    // Levels are not ordered by severity: UI_HIDDEN (20) is numerically above RUNNING_CRITICAL (15),
    // but only means the app went to the background. Match levels exactly.
    // Coil trims its own memory cache through its own ComponentCallbacks2.
    when (level) {
      ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL,
      ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> {
        clearDataUriBitmapCache()
        BlurredThumbBitmapCache.clear()
        clearWallpaperPatternCache()
        clearAvatarRingBitmapCache()
        trimRichTextCaches(aggressive = true)
        com.example.data.anime.OnDeviceAnimeEngine.trimMemoryCaches(aggressive = true)
        if (::repository.isInitialized) repository.trimMemoryCaches(aggressive = true)
        runCatching { Coil.imageLoader(this).memoryCache?.clear() }
      }
      ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW,
      ComponentCallbacks2.TRIM_MEMORY_BACKGROUND,
      ComponentCallbacks2.TRIM_MEMORY_MODERATE -> {
        trimDataUriBitmapCache(aggressive = false)
        BlurredThumbBitmapCache.trim(aggressive = false)
        clearAvatarRingBitmapCache()
        trimRichTextCaches(aggressive = false)
        com.example.data.anime.OnDeviceAnimeEngine.trimMemoryCaches(aggressive = false)
        if (::repository.isInitialized) repository.trimMemoryCaches(aggressive = false)
      }
      // UI_HIDDEN and RUNNING_MODERATE: keep caches so returning to the app is instant.
    }
  }

  override fun onLowMemory() {
    super.onLowMemory()
    clearDataUriBitmapCache()
    BlurredThumbBitmapCache.clear()
    clearWallpaperPatternCache()
    clearAvatarRingBitmapCache()
    trimRichTextCaches(aggressive = true)
    com.example.data.anime.OnDeviceAnimeEngine.trimMemoryCaches(aggressive = true)
    if (::repository.isInitialized) repository.trimMemoryCaches(aggressive = true)
    runCatching { Coil.imageLoader(this).memoryCache?.clear() }
  }

  private fun registerNetworkCallbackSafely() {
    runCatching {
      val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
      val callback =
        object : ConnectivityManager.NetworkCallback() {
          override fun onAvailable(network: Network) {
            syncEngine.onNetworkAvailable()
          }
        }
      cm.registerDefaultNetworkCallback(callback)
      networkCallback = callback
    }.onFailure { t ->
      Log.w("CardinalApp", "registerDefaultNetworkCallback failed safely: ${t.message}")
    }
  }

  override fun newImageLoader(): ImageLoader {
    val okHttpClient =
      sharedOkHttpClient
        .newBuilder()
        .addInterceptor { chain ->
          val req =
            chain
              .request()
              .newBuilder()
              .header(
                "Accept",
                "image/webp,image/png,image/jpeg,image/gif,image/bmp,image/*;q=0.8",
              )
              .build()
          chain.proceed(req)
        }
        .build()

    return ImageLoader.Builder(this)
      .okHttpClient(okHttpClient)
      .components {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          add(ImageDecoderDecoder.Factory())
        } else {
          add(GifDecoder.Factory())
        }
        add(VideoFrameDecoder.Factory())
      }
      .allowHardware(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !effectiveUltraLowEnd)
      .allowRgb565(true)
      .bitmapConfig(if (effectiveLowRam) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888)
      .bitmapFactoryMaxParallelism(
        when {
          effectiveUltraLowEnd -> 1
          effectiveLowRam -> 2
          else -> 4
        }
      )
      .memoryCache {
        MemoryCache.Builder(this)
          .maxSizePercent(
            when {
              effectiveUltraLowEnd -> 0.08
              effectiveLowRam -> 0.12
              else -> 0.16
            }
          )
          .weakReferencesEnabled(!effectiveUltraLowEnd)
          .build()
      }
      .diskCache {
        DiskCache.Builder()
          .directory(cacheDir.resolve("cardinal_image_cache_v3"))
          .maxSizeBytes(
            when {
              effectiveUltraLowEnd -> 32L * 1024L * 1024L
              effectiveLowRam -> 64L * 1024L * 1024L
              else -> 100L * 1024L * 1024L
            }
          )
          .build()
      }
      .eventListener(
        object : EventListener {
          override fun onError(request: ImageRequest, result: ErrorResult) {
            Log.w(
              "CardinalImage",
              "Image load failed for ${request.data}: ${result.throwable.javaClass.simpleName}: ${result.throwable.message}",
            )
          }
        }
      )
      .respectCacheHeaders(false)
      .build()
  }

  companion object {
    private const val PERF_PREFS_NAME = "cardinal_perf_mirror"
    private const val KEY_ULTRA_LITE_MODE = "ultra_lite_mode"

    @Volatile var isLowRamProfile: Boolean = false
      private set

    @Volatile var isUltraLowEndProfile: Boolean = false
      private set

    @Volatile var ultraLiteModePref: String = "auto"

    val effectiveUltraLowEnd: Boolean
      get() =
        when (ultraLiteModePref) {
          "on" -> true
          "off" -> false
          else -> isUltraLowEndProfile
        }

    val effectiveLowRam: Boolean
      get() = effectiveUltraLowEnd || isLowRamProfile
  }
}
