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
import com.example.data.media.CardinalDownloadManager
import com.example.data.media.CardinalGifRepository
import com.example.data.media.PomfUploadService
import com.example.data.media.VoicePlayerManager
import com.example.data.repository.CardinalRepository
import com.example.sync.CardinalSyncEngine
import com.example.ui.components.clearDataUriBitmapCache
import com.example.ui.components.trimDataUriBitmapCache
import com.example.ui.components.trimRichTextCaches
import com.example.ui.theme.clearWallpaperPatternCache
import com.example.util.CardinalNotificationHelper
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
    val dispatcher =
      Dispatcher().apply {
        maxRequests = if (isLowRamProfile) 12 else 24
        maxRequestsPerHost = if (isLowRamProfile) 5 else 10
      }
    OkHttpClient.Builder()
      .dispatcher(dispatcher)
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

  @Volatile private var callManagerCreated = false
  val callManager: CardinalCallManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
    callManagerCreated = true
    CardinalCallManager(this, repository)
  }

  private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var networkCallback: ConnectivityManager.NetworkCallback? = null

  override fun onCreate() {
    super.onCreate()
    isLowRamProfile = runCatching {
      val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
      if (am == null) {
        false
      } else {
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val totalGb = memInfo.totalMem.toDouble() / (1024.0 * 1024.0 * 1024.0)
        val cores = Runtime.getRuntime().availableProcessors()
        am.isLowRamDevice ||
          am.memoryClass <= 256 ||
          totalGb in 0.1..4.3 ||
          (cores <= 4 && totalGb <= 6.5) ||
          (Build.VERSION.SDK_INT <= Build.VERSION_CODES.R && totalGb <= 6.2)
      }
    }.getOrDefault(false)
    Coil.setImageLoader(this)
    runCatching { CardinalNotificationHelper.ensureChannels(this) }
    repository = CardinalRepository(this)
    syncEngine = CardinalSyncEngine(repository)
    downloadManager = CardinalDownloadManager(this, sharedOkHttpClient)
    syncEngine.setCallSyncListener { incoming, activeMap ->
      if (callManagerCreated || incoming != null || activeMap.isNotEmpty()) {
        callManager.onSyncSnapshot(incoming, activeMap)
      }
    }
    registerNetworkCallbackSafely()
    appScope.launch {
      runCatching {
        downloadManager.hydrateIfNeeded()
        val prefs = repository.prefs.downloadPreferencesFlow.first()
        downloadManager.applyRetentionPolicyIfNeeded(prefs.retentionDays)
      }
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
        clearWallpaperPatternCache()
        trimRichTextCaches(aggressive = true)
        if (::repository.isInitialized) repository.trimMemoryCaches(aggressive = true)
        runCatching { Coil.imageLoader(this).memoryCache?.clear() }
      }
      ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW,
      ComponentCallbacks2.TRIM_MEMORY_BACKGROUND,
      ComponentCallbacks2.TRIM_MEMORY_MODERATE -> {
        trimDataUriBitmapCache(aggressive = false)
        trimRichTextCaches(aggressive = false)
        if (::repository.isInitialized) repository.trimMemoryCaches(aggressive = false)
      }
      // UI_HIDDEN and RUNNING_MODERATE: keep caches so returning to the app is instant.
    }
  }

  override fun onLowMemory() {
    super.onLowMemory()
    clearDataUriBitmapCache()
    clearWallpaperPatternCache()
    trimRichTextCaches(aggressive = true)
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
      .allowHardware(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
      .allowRgb565(true)
      .bitmapConfig(if (isLowRamProfile) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888)
      .memoryCache {
        MemoryCache.Builder(this)
          .maxSizePercent(if (isLowRamProfile) 0.08 else 0.15)
          .weakReferencesEnabled(!isLowRamProfile)
          .build()
      }
      .diskCache {
        DiskCache.Builder()
          .directory(cacheDir.resolve("cardinal_image_cache_v3"))
          .maxSizeBytes(if (isLowRamProfile) 64L * 1024L * 1024L else 100L * 1024L * 1024L)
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
    @Volatile var isLowRamProfile: Boolean = false
      private set
  }
}
