package com.example.data.media

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.FileDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.example.CardinalApplication
import java.io.File
import okhttp3.OkHttpClient

/**
 * Shared Media3 LRU stream cache backed by OkHttp so remote videos start instantly
 * and support HTTP Range seeking without waiting for a full download.
 */
@OptIn(UnstableApi::class)
object CardinalVideoCache {
  private const val CACHE_DIR_NAME = "cardinal_video_stream_cache"
  private const val NORMAL_MAX_BYTES = 180L * 1024L * 1024L
  private const val LOW_RAM_MAX_BYTES = 90L * 1024L * 1024L

  private val lock = Any()
  @Volatile private var simpleCache: SimpleCache? = null

  private fun cacheDir(context: Context): File =
    File(context.applicationContext.cacheDir, CACHE_DIR_NAME)

  fun getCache(context: Context): SimpleCache {
    simpleCache?.let { return it }
    synchronized(lock) {
      simpleCache?.let { return it }
      val appCtx = context.applicationContext
      val dir = cacheDir(appCtx).apply { mkdirs() }
      val maxBytes = if (CardinalApplication.isLowRamProfile) LOW_RAM_MAX_BYTES else NORMAL_MAX_BYTES
      val evictor = LeastRecentlyUsedCacheEvictor(maxBytes)
      val dbProvider = StandaloneDatabaseProvider(appCtx)
      val created = SimpleCache(dir, evictor, dbProvider)
      simpleCache = created
      return created
    }
  }

  fun createDataSourceFactory(
    context: Context,
    okHttpClient: OkHttpClient,
  ): DataSource.Factory {
    val upstream =
      OkHttpDataSource.Factory(okHttpClient)
        .setUserAgent(
          "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        )
    return CacheDataSource.Factory()
      .setCache(getCache(context))
      .setUpstreamDataSourceFactory(upstream)
      .setCacheReadDataSourceFactory(FileDataSource.Factory())
      .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
  }

  fun streamCacheSizeBytes(context: Context): Long {
    val dir = cacheDir(context)
    if (!dir.exists()) return 0L
    var total = 0L
    runCatching {
      dir.walkTopDown().forEach { f ->
        if (f.isFile) total += f.length()
      }
    }
    return total
  }

  fun clearStreamCache(context: Context) {
    synchronized(lock) {
      runCatching {
        simpleCache?.release()
      }
      simpleCache = null
      runCatching {
        val dir = cacheDir(context)
        if (dir.exists()) dir.deleteRecursively()
      }
    }
  }
}
