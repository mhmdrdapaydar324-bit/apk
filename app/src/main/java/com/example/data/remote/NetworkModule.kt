package com.example.data.remote

import android.os.Build
import com.example.BuildConfig
import com.example.data.model.ApiEnvelope
import com.example.data.model.CardinalConstants
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type
import java.util.concurrent.TimeUnit
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

sealed interface ApiResult<out T> {
  data class Success<T>(val data: T, val message: String? = null) : ApiResult<T>

  data class Error(
    val httpCode: Int,
    val errorCode: String,
    val message: String,
    val fieldErrors: Map<String, String> = emptyMap(),
    val waitSeconds: Int? = null,
  ) : ApiResult<Nothing> {
    val isRouteMissing: Boolean
      get() = httpCode == 404 || httpCode == 405
  }
}

class TokenProvider {
  @Volatile var token: String? = null
}

/**
 * PHP's json_encode() serializes empty associative arrays as `[]` instead of `{}`.
 * This Moshi factory safely handles `[]` or `null` for any `Map<K, V>` field without crashing.
 */
private class LenientMapAdapterFactory : JsonAdapter.Factory {
  override fun create(
    type: Type,
    annotations: MutableSet<out Annotation>,
    moshi: Moshi,
  ): JsonAdapter<*>? {
    val rawType = Types.getRawType(type)
    if (rawType != Map::class.java && rawType != MutableMap::class.java) return null
    val keyValueTypes =
      if (type is ParameterizedType) type.actualTypeArguments
      else arrayOf(Any::class.java, Any::class.java)
    val keyAdapter = moshi.adapter<Any>(keyValueTypes[0])
    val valueAdapter = moshi.adapter<Any>(keyValueTypes[1])

    return object : JsonAdapter<Map<Any?, Any?>>() {
      override fun fromJson(reader: JsonReader): Map<Any?, Any?>? {
        return when (reader.peek()) {
          JsonReader.Token.NULL -> {
            reader.nextNull<Any>()
            emptyMap()
          }
          JsonReader.Token.BEGIN_ARRAY -> {
            reader.beginArray()
            while (reader.hasNext()) {
              reader.skipValue()
            }
            reader.endArray()
            emptyMap()
          }
          JsonReader.Token.BEGIN_OBJECT -> {
            val map = LinkedHashMap<Any?, Any?>()
            reader.beginObject()
            while (reader.hasNext()) {
              val keyName = reader.nextName()
              val key: Any? =
                if (keyValueTypes[0] == String::class.java || keyValueTypes[0] == Any::class.java) {
                  keyName
                } else {
                  keyAdapter.fromJsonValue(keyName)
                }
              val value = valueAdapter.fromJson(reader)
              if (key != null) {
                map[key] = value
              }
            }
            reader.endObject()
            map
          }
          else -> {
            reader.skipValue()
            emptyMap()
          }
        }
      }

      override fun toJson(writer: JsonWriter, value: Map<Any?, Any?>?) {
        if (value == null) {
          writer.nullValue()
          return
        }
        writer.beginObject()
        for ((k, v) in value) {
          writer.name(k?.toString() ?: "")
          valueAdapter.toJson(writer, v)
        }
        writer.endObject()
      }
    }
  }
}

private class LenientListAdapterFactory : JsonAdapter.Factory {
  override fun create(
    type: Type,
    annotations: MutableSet<out Annotation>,
    moshi: Moshi,
  ): JsonAdapter<*>? {
    val rawType = Types.getRawType(type)
    if (rawType != List::class.java && rawType != MutableList::class.java) return null
    val elementType =
      if (type is ParameterizedType) type.actualTypeArguments[0] else Any::class.java
    val elementAdapter = moshi.adapter<Any>(elementType)

    return object : JsonAdapter<List<Any?>>() {
      override fun fromJson(reader: JsonReader): List<Any?> {
        return when (reader.peek()) {
          JsonReader.Token.NULL -> {
            reader.nextNull<Any>()
            emptyList()
          }
          JsonReader.Token.BEGIN_OBJECT -> {
            reader.beginObject()
            while (reader.hasNext()) {
              reader.nextName()
              reader.skipValue()
            }
            reader.endObject()
            emptyList()
          }
          JsonReader.Token.BEGIN_ARRAY -> {
            val list = ArrayList<Any?>()
            reader.beginArray()
            while (reader.hasNext()) {
              val item = elementAdapter.fromJson(reader)
              if (item != null) {
                list.add(item)
              }
            }
            reader.endArray()
            list
          }
          else -> {
            reader.skipValue()
            emptyList()
          }
        }
      }

      override fun toJson(writer: JsonWriter, value: List<Any?>?) {
        if (value == null) {
          writer.nullValue()
          return
        }
        writer.beginArray()
        for (item in value) {
          elementAdapter.toJson(writer, item)
        }
        writer.endArray()
      }
    }
  }
}

object NetworkModule {
  val moshi: Moshi =
    Moshi.Builder()
      .add(LenientMapAdapterFactory())
      .add(LenientListAdapterFactory())
      .addLast(KotlinJsonAdapterFactory())
      .build()

  private const val MAX_ERROR_BODY_BYTES = 65_536L

  private val ERROR_LEAK_INDICATORS = listOf(
    "/home/",
    ".php",
    "SQLSTATE",
    "PDOException",
    "Fatal error",
    "Stack trace",
    "Uncaught Exception",
    "Warning:",
    "Notice:",
    "Deprecated:",
  )

  private val errorEnvelopeAdapter by lazy {
    val type = Types.newParameterizedType(ApiEnvelope::class.java, Any::class.java)
    moshi.adapter<ApiEnvelope<Any>>(type)
  }

  fun createApiService(tokenProvider: TokenProvider): CardinalApiService {
    val deviceName =
      "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(120).ifEmpty { "Android Device" }

    val authInterceptor = Interceptor { chain ->
      val original = chain.request()
      val builder =
        original
          .newBuilder()
          .header("Accept", "application/json")
          .header("User-Agent", "CardinalAndroid/3.5.8 (Android)")
          .header("X-Platform", "android")
          .header("X-Device-Name", deviceName)
          .header("Cache-Control", "no-cache, no-store")
          .header("Pragma", "no-cache")
      val reqBody = original.body
      if (reqBody != null && original.header("Content-Type").isNullOrBlank() && reqBody.contentType() == null) {
        builder.header("Content-Type", "application/json; charset=UTF-8")
      }

      val currentToken = tokenProvider.token
      if (!currentToken.isNullOrBlank()) {
        builder.header("Authorization", "Bearer $currentToken")
        builder.header("X-Auth-Token", currentToken)
      }
      chain.proceed(builder.build())
    }

    val logging =
      HttpLoggingInterceptor().apply {
        level =
          if (BuildConfig.DEBUG && !com.example.CardinalApplication.effectiveUltraLowEnd)
            HttpLoggingInterceptor.Level.BASIC
          else HttpLoggingInterceptor.Level.NONE
      }

    val ultraLite = com.example.CardinalApplication.effectiveUltraLowEnd
    val lowRam = com.example.CardinalApplication.effectiveLowRam
    val apiDispatcher =
      Dispatcher().apply {
        maxRequests =
          when {
            ultraLite -> 6
            lowRam -> 10
            else -> 20
          }
        maxRequestsPerHost =
          when {
            ultraLite -> 3
            lowRam -> 4
            else -> 8
          }
      }
    val apiPool =
      when {
        ultraLite -> ConnectionPool(2, 90, TimeUnit.SECONDS)
        lowRam -> ConnectionPool(3, 2, TimeUnit.MINUTES)
        else -> ConnectionPool(5, 5, TimeUnit.MINUTES)
      }

    val client =
      OkHttpClient.Builder()
        .dispatcher(apiDispatcher)
        .connectionPool(apiPool)
        .cache(null)
        .addInterceptor(authInterceptor)
        .addInterceptor(logging)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .build()

    return Retrofit.Builder()
      .baseUrl(CardinalConstants.BASE_URL)
      .client(client)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(CardinalApiService::class.java)
  }

  fun <T> parseResponse(response: Response<ApiEnvelope<T>>): ApiResult<T> {
    if (response.isSuccessful) {
      val body = response.body()
      if (body != null && body.ok && body.data != null) {
        return ApiResult.Success(body.data, body.message)
      }
      return ApiResult.Error(
        httpCode = response.code(),
        errorCode = body?.errorCode ?: "EMPTY_RESPONSE",
        message = body?.message ?: "پاسخ نامعتبر از سرور دریافت شد.",
      )
    }

    val rawError =
      runCatching {
        response.errorBody()?.use { errBody ->
          val src = errBody.source()
          src.request(MAX_ERROR_BODY_BYTES)
          val bytes = src.buffer.snapshot(minOf(src.buffer.size, MAX_ERROR_BODY_BYTES).toInt())
          bytes.utf8()
        }
      }.getOrNull()
    if (!rawError.isNullOrBlank()) {
      try {
        val parsed = errorEnvelopeAdapter.fromJson(rawError)
        if (parsed != null) {
          val waitSeconds = (parsed.errors?.get("wait_seconds") as? Number)?.toInt()
          val fields =
            parsed.errors
              ?.mapNotNull { (k, v) -> if (v is String) k to v else null }
              ?.toMap() ?: emptyMap()
          val resolvedCode = parsed.errorCode ?: "HTTP_${response.code()}"
          return ApiResult.Error(
            httpCode = response.code(),
            errorCode = resolvedCode,
            message = sanitizeServerError(parsed.message, response.code(), resolvedCode),
            fieldErrors = fields,
            waitSeconds = waitSeconds,
          )
        }
      } catch (_: Exception) {
        // Fallback below
      }
    }

    return ApiResult.Error(
      httpCode = response.code(),
      errorCode = "HTTP_${response.code()}",
      message = sanitizeServerError(null, response.code(), null),
    )
  }

  fun sanitizeServerError(
    raw: String?,
    httpCode: Int,
    errorCode: String? = null,
  ): String {
    if (httpCode == 503 || errorCode.equals("SERVICE_BUSY", ignoreCase = true)) {
      return "سرور لحظه‌ای شلوغ است؛ لطفاً چند ثانیه بعد دوباره تلاش کنید."
    }
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return defaultMessageForCode(httpCode)
    if (ERROR_LEAK_INDICATORS.any { trimmed.contains(it, ignoreCase = true) }) {
      return if (httpCode in 500..599) {
        "خطای موقت در سرور کاردینال رخ داد."
      } else {
        defaultMessageForCode(httpCode)
      }
    }
    return trimmed
  }

  private fun defaultMessageForCode(code: Int): String =
    when (code) {
      401 -> "نشست شما منقضی شده است. لطفاً دوباره وارد شوید."
      403 -> "شما دسترسی لازم برای این عملیات را ندارید."
      404 -> "مورد درخواستی یافت نشد."
      429 -> "تعداد درخواست‌ها بیش از حد مجاز است. کمی صبر کنید."
      503 -> "سرور لحظه‌ای شلوغ است؛ لطفاً چند ثانیه بعد دوباره تلاش کنید."
      in 500..599 -> "خطای موقت در سرور کاردینال رخ داد."
      else -> "خطا در برقراری ارتباط با سرور (کد $code)."
    }
}
