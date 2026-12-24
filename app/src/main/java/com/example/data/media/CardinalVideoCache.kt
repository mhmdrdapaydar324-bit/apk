package com.example.data.media

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.FileDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.example.CardinalApplication
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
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
  private const val STREAM_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

  private val STREAM_HEADERS =
    mapOf(
      "Accept" to "*/*",
      "Accept-Encoding" to "identity",
      "Connection" to "keep-alive",
    )

  private val lock = Any()
  @Volatile private var simpleCache: SimpleCache? = null
  @Volatile private var streamOkHttpClient: OkHttpClient? = null

  private fun cacheDir(context: Context): File =
    File(context.applicationContext.cacheDir, CACHE_DIR_NAME)

  fun createVideoStreamHttpClient(baseClient: OkHttpClient): OkHttpClient {
    streamOkHttpClient?.let { return it }
    synchronized(lock) {
      streamOkHttpClient?.let { return it }
      val built =
        baseClient
          .newBuilder()
          .connectTimeout(75, TimeUnit.SECONDS)
          .readTimeout(120, TimeUnit.SECONDS)
          .writeTimeout(60, TimeUnit.SECONDS)
          .callTimeout(0, TimeUnit.SECONDS)
          .retryOnConnectionFailure(true)
          .followRedirects(true)
          .followSslRedirects(true)
          .build()
      streamOkHttpClient = built
      return built
    }
  }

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

  private fun buildOkHttpUpstream(
    okHttpClient: OkHttpClient,
    referer: String? = null,
  ): OkHttpDataSource.Factory {
    val headers =
      if (referer.isNullOrBlank()) {
        STREAM_HEADERS
      } else {
        val mutable = STREAM_HEADERS.toMutableMap()
        mutable["Referer"] = referer
        HtmlVideoUrlResolver.originForUrl(referer)?.let { mutable["Origin"] = it }
        mutable
      }
    return OkHttpDataSource.Factory(createVideoStreamHttpClient(okHttpClient))
      .setUserAgent(STREAM_USER_AGENT)
      .setDefaultRequestProperties(headers)
  }

  fun createDataSourceFactory(
    context: Context,
    okHttpClient: OkHttpClient,
    referer: String? = null,
  ): DataSource.Factory {
    return CacheDataSource.Factory()
      .setCache(getCache(context))
      .setUpstreamDataSourceFactory(buildOkHttpUpstream(okHttpClient, referer))
      .setCacheReadDataSourceFactory(FileDataSource.Factory())
      .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
  }

  fun createDirectDataSourceFactory(
    okHttpClient: OkHttpClient,
    referer: String? = null,
  ): DataSource.Factory =
    buildOkHttpUpstream(okHttpClient, referer)

  class SlowServerLoadErrorHandlingPolicy : DefaultLoadErrorHandlingPolicy(10) {
    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
      val ex = loadErrorInfo.exception
      val errorCount = loadErrorInfo.errorCount
      if (ex is HttpDataSource.InvalidResponseCodeException) {
        return when (ex.responseCode) {
          401, 403, 404, 410 -> {
            if (errorCount >= 2) C.TIME_UNSET else minOf(2000L, 1000L * errorCount)
          }
          408, 429, 500, 502, 503, 504 -> {
            if (errorCount > 10) C.TIME_UNSET else minOf(6500L, 1200L * errorCount)
          }
          else -> super.getRetryDelayMsFor(loadErrorInfo)
        }
      }
      if (
        ex is SocketTimeoutException ||
          ex is EOFException ||
          ex is HttpDataSource.HttpDataSourceException ||
          ex is IOException
      ) {
        return if (errorCount > 10) C.TIME_UNSET else minOf(6500L, 1200L * errorCount)
      }
      return super.getRetryDelayMsFor(loadErrorInfo)
    }

    override fun getMinimumLoadableRetryCount(dataType: Int): Int = 10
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
