package com.example.ai.data.remote

import java.net.URI
import java.util.concurrent.TimeUnit
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Protocol

/**
 * Completely isolated OkHttp clients for Hushyar AI.
 * Zero connection to best-zone.ir and zero Cardinal interceptors/tokens.
 */
object HushyarNetworkClient {

  const val MOBILE_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

  private val sharedPool = ConnectionPool(6, 3, TimeUnit.MINUTES)

  val apiClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectionPool(sharedPool)
      .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
      .connectTimeout(30, TimeUnit.SECONDS)
      .readTimeout(30, TimeUnit.SECONDS)
      .writeTimeout(30, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .retryOnConnectionFailure(true)
      .build()
  }

  val streamClient: OkHttpClient by lazy {
    apiClient.newBuilder()
      .connectTimeout(30, TimeUnit.SECONDS)
      .readTimeout(90, TimeUnit.SECONDS)
      .writeTimeout(30, TimeUnit.SECONDS)
      .retryOnConnectionFailure(false)
      .build()
  }

  val translateClient: OkHttpClient by lazy {
    apiClient.newBuilder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(15, TimeUnit.SECONDS)
      .writeTimeout(15, TimeUnit.SECONDS)
      .followRedirects(false)
      .followSslRedirects(false)
      .retryOnConnectionFailure(false)
      .build()
  }

  fun isSafeHttpUrl(rawUrl: String?): Boolean {
    if (rawUrl.isNullOrBlank()) return false
    val scheme = runCatching { URI(rawUrl.trim()).scheme?.lowercase() }.getOrNull()
    return scheme == "http" || scheme == "https"
  }

  fun safeHttpUrlOrNull(rawUrl: String?): String? {
    val clean = rawUrl?.trim().orEmpty()
    return if (isSafeHttpUrl(clean)) clean else null
  }
}
