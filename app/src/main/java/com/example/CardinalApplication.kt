package com.example

import android.app.ActivityManager
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.util.Log
import coil.Coil
import coil.EventListener
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.ErrorResult
import coil.request.ImageRequest
import com.example.data.repository.CardinalRepository
import com.example.sync.CardinalSyncEngine
import com.example.ui.components.clearDataUriBitmapCache
import com.example.ui.components.trimDataUriBitmapCache
import com.example.ui.components.trimRichTextCaches
import com.example.ui.theme.clearWallpaperPatternCache
import com.example.util.CardinalNotificationHelper
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Protocol

class CardinalApplication : Application(), ImageLoaderFactory {
  lateinit var repository: CardinalRepository
    private set

  lateinit var syncEngine: CardinalSyncEngine
    private set

  private var networkCallback: ConnectivityManager.NetworkCallback? = null
  @Volatile private var isLowRamProfile: Boolean = false

  override fun onCreate() {
    super.onCreate()
    isLowRamProfile = runCatching {
      val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
      am != null && (am.isLowRamDevice || am.memoryClass <= 192)
    }.getOrDefault(false)
    Coil.setImageLoader(this)
    runCatching { CardinalNotificationHelper.ensureChannels(this) }
    repository = CardinalRepository(this)
    syncEngine = CardinalSyncEngine(repository)
    registerNetworkCallbackSafely()
  }

  @Suppress("DEPRECATION")
  override fun onTrimMemory(level: Int) {
    super.onTrimMemory(level)
    when {
      level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
        level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> {
        clearDataUriBitmapCache()
        clearWallpaperPatternCache()
        trimRichTextCaches(aggressive = true)
        if (::repository.isInitialized) repository.trimMemoryCaches(aggressive = true)
        runCatching { Coil.imageLoader(this).memoryCache?.clear() }
      }
      level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
        level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE -> {
        trimDataUriBitmapCache(aggressive = true)
        trimRichTextCaches(aggressive = false)
        if (::repository.isInitialized) repository.trimMemoryCaches(aggressive = false)
        runCatching { Coil.imageLoader(this).memoryCache?.trimMemory(level) }
      }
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
      OkHttpClient.Builder()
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
      .allowHardware(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
      .allowRgb565(true)
      .memoryCache {
        MemoryCache.Builder(this)
          .maxSizePercent(if (isLowRamProfile) 0.10 else 0.15)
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
}
