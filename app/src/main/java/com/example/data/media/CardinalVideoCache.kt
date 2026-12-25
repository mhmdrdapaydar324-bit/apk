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
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.internal.http2.StreamResetException

/**
 * Prefers IPv4 addresses before IPv6 so mobile networks with broken AAAA routes
 * connect immediately instead of stalling 20-30s on unreachable IPv6 addresses.
 * IPv6 addresses are retained at the end so IPv6-only networks continue to work.
 */
object Ipv4FirstDns : Dns {
  override fun lookup(hostname: String): List<InetAddress> {
    val addresses = Dns.SYSTEM.lookup(hostname)
    if (addresses.size <= 1) return addresses
    val v4 = ArrayList<InetAddress>(addresses.size)
    val v6 = ArrayList<InetAddress>(addresses.size)
    for (addr in addresses) {
      if (addr is Inet4Address) v4.add(addr) else v6.add(addr)
    }
    if (v4.isEmpty() || v6.isEmpty()) return addresses
    v4.addAll(v6)
    return v4
  }
}

/**
 * Shared Media3 LRU stream cache backed by a hardened HTTP/1.1 + IPv4-first OkHttp client
 * so remote videos start cleanly and survive slow CDNs without HTTP/2 PROTOCOL_ERROR stalls.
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
          .dns(Ipv4FirstDns)
          .protocols(listOf(Protocol.HTTP_1_1))
          .connectionPool(ConnectionPool(4, 90, TimeUnit.SECONDS))
          .connectTimeout(90, TimeUnit.SECONDS)
          .readTimeout(180, TimeUnit.SECONDS)
          .writeTimeout(90, TimeUnit.SECONDS)
          .callTimeout(0, TimeUnit.SECONDS)
          .retryOnConnectionFailure(true)
          .followRedirects(true)
          .followSslRedirects(true)
          .build()
      streamOkHttpClient = built
      return built
    }
  }

  fun getVideoOkHttpClient(context: Context): OkHttpClient {
    streamOkHttpClient?.let { return it }
    val app = context.applicationContext as CardinalApplication
    return createVideoStreamHttpClient(app.sharedOkHttpClient)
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
    includeOrigin: Boolean = true,
    stripAcceptEncoding: Boolean = false,
  ): OkHttpDataSource.Factory {
    val headers =
      if (referer.isNullOrBlank() && !stripAcceptEncoding) {
        STREAM_HEADERS
      } else {
        val mutable = STREAM_HEADERS.toMutableMap()
        if (stripAcceptEncoding) {
          mutable.remove("Accept-Encoding")
        }
        if (!referer.isNullOrBlank()) {
          mutable["Referer"] = referer
          if (includeOrigin) {
            HtmlVideoUrlResolver.originForUrl(referer)?.let { mutable["Origin"] = it }
          }
        }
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
    includeOrigin: Boolean = true,
    stripAcceptEncoding: Boolean = false,
  ): DataSource.Factory {
    return CacheDataSource.Factory()
      .setCache(getCache(context))
      .setUpstreamDataSourceFactory(
        buildOkHttpUpstream(
          okHttpClient = okHttpClient,
          referer = referer,
          includeOrigin = includeOrigin,
          stripAcceptEncoding = stripAcceptEncoding,
        )
      )
      .setCacheReadDataSourceFactory(FileDataSource.Factory())
      .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
  }

  fun createDirectDataSourceFactory(
    okHttpClient: OkHttpClient,
    referer: String? = null,
    includeOrigin: Boolean = true,
    stripAcceptEncoding: Boolean = false,
  ): DataSource.Factory =
    buildOkHttpUpstream(
      okHttpClient = okHttpClient,
      referer = referer,
      includeOrigin = includeOrigin,
      stripAcceptEncoding = stripAcceptEncoding,
    )

  class SlowServerLoadErrorHandlingPolicy : DefaultLoadErrorHandlingPolicy(12) {
    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
      val ex = loadErrorInfo.exception
      val errorCount = loadErrorInfo.errorCount
      if (ex is HttpDataSource.InvalidResponseCodeException) {
        return when (ex.responseCode) {
          401, 403, 404, 410 -> C.TIME_UNSET
          408, 429, 500, 502, 503, 504 -> {
            if (errorCount > 12) C.TIME_UNSET else minOf(8_000L, 800L * errorCount)
          }
          else -> super.getRetryDelayMsFor(loadErrorInfo)
        }
      }
      if (
        ex is SocketTimeoutException ||
          ex is ConnectException ||
          ex is UnknownHostException ||
          ex is EOFException ||
          ex is InterruptedIOException ||
          ex is StreamResetException ||
          ex is HttpDataSource.HttpDataSourceException ||
          ex is IOException
      ) {
        return if (errorCount > 12) C.TIME_UNSET else minOf(8_000L, 800L * errorCount)
      }
      return super.getRetryDelayMsFor(loadErrorInfo)
    }

    override fun getMinimumLoadableRetryCount(dataType: Int): Int = 12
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
