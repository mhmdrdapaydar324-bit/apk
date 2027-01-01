package com.example.ai.data.remote

import java.io.IOException
import java.net.URLEncoder
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject

data class TempMailMessage(
  val id: String,
  val subject: String,
  val bodyText: String,
  val bodyHtml: String,
) {
  fun extractCode(): String? = TempMailClient.extractVerificationCode(
    subject + "\n" + bodyText + "\n" + bodyHtml,
  )
}

class TempMailClient(
  private val client: OkHttpClient = HushyarNetworkClient.apiClient,
) {

  suspend fun fetchPublicDomains(limit: Int = 3): List<String> = withContext(Dispatchers.IO) {
    val body = executeWithRetry {
      Request.Builder()
        .url(URL_DOMAINS)
        .get()
        .applyHeaders()
        .build()
    }
    val json = JSONObject(body)
    val arr = json.optJSONArray("domains") ?: JSONArray()
    val domains = mutableListOf<String>()
    for (i in 0 until arr.length()) {
      val obj = arr.optJSONObject(i) ?: continue
      val type = obj.optString("type").lowercase()
      val name = obj.optString("name").trim()
      if (name.isNotEmpty() && (type.isEmpty() || type == "public") && !domains.contains(name)) {
        domains.add(name)
      }
    }
    if (domains.isEmpty()) throw IOException("دامنه ایمیل موقت در دسترس نیست")
    domains.take(limit.coerceAtLeast(1))
  }

  suspend fun createMailbox(domain: String): String = withContext(Dispatchers.IO) {
    val payload =
      JSONObject()
        .put("min_name_length", 10)
        .put("max_name_length", 10)
        .put("domain", domain.trim())
        .toString()
        .toRequestBody(JSON_MEDIA_TYPE)
    val body = executeWithRetry {
      Request.Builder()
        .url(URL_NEW_EMAIL)
        .post(payload)
        .applyHeaders()
        .header("Content-Type", "application/json")
        .build()
    }
    val email = JSONObject(body).optString("email").trim()
    if (email.isEmpty()) throw IOException("ساخت ایمیل موقت ناموفق بود")
    email
  }

  suspend fun fetchMessages(email: String): List<TempMailMessage> = withContext(Dispatchers.IO) {
    val encoded = URLEncoder.encode(email.trim(), "UTF-8").replace("+", "%20")
    val url = "$BASE_URL/email/$encoded/messages"
    val request =
      Request.Builder()
        .url(url)
        .get()
        .applyHeaders()
        .build()
    val body = executeSingle(request)
    if (body.isBlank()) return@withContext emptyList()
    val arr = runCatching { JSONArray(body) }.getOrNull() ?: return@withContext emptyList()
    buildList {
      for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        add(
          TempMailMessage(
            id = obj.optString("id"),
            subject = obj.optString("subject"),
            bodyText = obj.optString("body_text"),
            bodyHtml = obj.optString("body_html"),
          ),
        )
      }
    }
  }

  private fun Request.Builder.applyHeaders(): Request.Builder =
    this
      .header("Application-Name", "web")
      .header("Application-Version", "2.4.2")
      .header("Origin", "https://temp-mail.io")
      .header("Referer", "https://temp-mail.io/")
      .header("User-Agent", HushyarNetworkClient.MOBILE_USER_AGENT)
      .header("Accept", "application/json, text/plain, */*")

  private suspend fun executeWithRetry(requestBuilder: () -> Request): String {
    var lastError: Throwable? = null
    repeat(MAX_RETRIES) { attempt ->
      try {
        return executeSingle(requestBuilder())
      } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
      } catch (e: Throwable) {
        lastError = e
        if (attempt < MAX_RETRIES - 1) {
          delay(RETRY_DELAY_MS)
        }
      }
    }
    throw lastError ?: IOException("خطا در ارتباط با سرویس ایمیل موقت")
  }

  private suspend fun executeSingle(request: Request): String {
    val call = client.newCall(request)
    val response = awaitResponse(call)
    return response.use { res ->
      if (!res.isSuccessful) {
        throw IOException("خطای سرویس ایمیل موقت (${res.code})")
      }
      res.body?.string().orEmpty()
    }
  }

  private suspend fun awaitResponse(call: Call): Response =
    suspendCancellableCoroutine { cont ->
      cont.invokeOnCancellation { call.cancel() }
      call.enqueue(
        object : Callback {
          override fun onFailure(call: Call, e: IOException) {
            if (cont.isActive) cont.resumeWithException(e)
          }

          override fun onResponse(call: Call, response: Response) {
            if (cont.isActive) cont.resume(response) else response.close()
          }
        },
      )
    }

  companion object {
    const val BASE_URL = "https://api.internal.temp-mail.io/api/v3"
    const val URL_DOMAINS = "$BASE_URL/domains"
    const val URL_NEW_EMAIL = "$BASE_URL/email/new"
    const val MAX_RETRIES = 3
    const val RETRY_DELAY_MS = 3_000L
    const val POLL_INTERVAL_MS = 5_000L
    const val POLL_TIMEOUT_MS = 120_000L

    private val JSON_MEDIA_TYPE = "application/json; charset=UTF-8".toMediaType()
    private val VERIFICATION_CODE_REGEX = Regex("""\b(\d{4,6})\b""")

    fun extractVerificationCode(text: String): String? {
      if (text.isBlank()) return null
      // Prefer a match in non-HTML / stripped content so CSS hex/sizes don't interfere
      val stripped = text.replace(Regex("<[^>]+>"), " ")
      return VERIFICATION_CODE_REGEX.find(stripped)?.groupValues?.getOrNull(1)
        ?: VERIFICATION_CODE_REGEX.find(text)?.groupValues?.getOrNull(1)
    }
  }
}
