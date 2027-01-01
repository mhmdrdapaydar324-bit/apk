package com.example.ai.data.remote

import com.example.ai.data.local.AiTranslationCacheEntity
import com.example.ai.data.local.HushyarDao
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject

data class TranslationResult(
  val text: String,
  val failed: Boolean = false,
  val fromCache: Boolean = false,
  val provider: String = "none",
)

class HushyarTranslator(
  private val dao: HushyarDao,
  private val client: OkHttpClient = HushyarNetworkClient.translateClient,
) {

  suspend fun translate(
    text: String,
    fromLang: String,
    toLang: String,
  ): TranslationResult = withContext(Dispatchers.IO) {
    val clean = text.trim()
    if (clean.isEmpty()) return@withContext TranslationResult(text = text, failed = false)
    val src = fromLang.trim().lowercase().ifEmpty { detectLang(clean) }
    val dst = toLang.trim().lowercase().ifEmpty { "fa" }
    if (src == dst) return@withContext TranslationResult(text = clean, failed = false)

    val cacheKey = buildCacheKey(src, dst, clean)
    val cached = runCatching { dao.getTranslationCache(cacheKey) }.getOrNull()
    if (cached != null && cached.translatedText.isNotBlank()) {
      return@withContext TranslationResult(
        text = cached.translatedText,
        failed = false,
        fromCache = true,
        provider = "cache",
      )
    }

    // 1. MyMemory (fast fallback on warning/quota)
    val myMemory = runCatching { translateWithMyMemory(clean, src, dst) }.getOrNull()
    if (!myMemory.isNullOrBlank()) {
      runCatching {
        dao.putTranslationCache(
          AiTranslationCacheEntity(
            cacheKey = cacheKey,
            translatedText = myMemory,
            createdAt = System.currentTimeMillis(),
          ),
        )
      }
      return@withContext TranslationResult(
        text = myMemory,
        failed = false,
        provider = "mymemory",
      )
    }

    // 2. Google Translate gtx
    val google = runCatching { translateWithGoogle(clean, src, dst) }.getOrNull()
    if (!google.isNullOrBlank()) {
      runCatching {
        dao.putTranslationCache(
          AiTranslationCacheEntity(
            cacheKey = cacheKey,
            translatedText = google,
            createdAt = System.currentTimeMillis(),
          ),
        )
      }
      return@withContext TranslationResult(
        text = google,
        failed = false,
        provider = "google",
      )
    }

    // 3. Final fallback: original text with failed = true
    TranslationResult(
      text = clean,
      failed = true,
      provider = "original",
    )
  }

  private suspend fun translateWithMyMemory(text: String, from: String, to: String): String? {
    val encText = URLEncoder.encode(text, "UTF-8")
    val url = "https://api.mymemory.translated.net/get?q=$encText&langpair=$from|$to"
    val request =
      Request.Builder()
        .url(url)
        .get()
        .header("User-Agent", HushyarNetworkClient.MOBILE_USER_AGENT)
        .build()
    val body = executeSingle(request)
    if (body.isBlank() || !body.trimStart().startsWith("{")) return null
    val root = JSONObject(body)
    val translated = root.optJSONObject("responseData")?.optString("translatedText").orEmpty().trim()
    if (translated.isEmpty()) return null
    if (translated.startsWith("MYMEMORY WARNING", ignoreCase = true)) return null
    return translated
  }

  private suspend fun translateWithGoogle(text: String, from: String, to: String): String? {
    val encText = URLEncoder.encode(text, "UTF-8")
    val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=$from&tl=$to&dt=t&q=$encText"
    val request =
      Request.Builder()
        .url(url)
        .get()
        .header("User-Agent", HushyarNetworkClient.MOBILE_USER_AGENT)
        .build()
    val body = executeSingle(request)
    if (body.isBlank() || !body.trimStart().startsWith("[")) return null
    val root = JSONArray(body)
    val segments = root.optJSONArray(0) ?: return null
    val out = StringBuilder()
    for (i in 0 until segments.length()) {
      val part = segments.optJSONArray(i)?.optString(0).orEmpty()
      out.append(part)
    }
    return out.toString().trim().takeIf { it.isNotEmpty() }
  }

  private suspend fun executeSingle(request: Request): String {
    val call = client.newCall(request)
    val response = awaitResponse(call)
    return response.use { res ->
      if (!res.isSuccessful) throw IOException("Translate HTTP ${res.code}")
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
    fun buildCacheKey(fromLang: String, toLang: String, text: String): String {
      val raw = "$fromLang|$toLang|$text"
      val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
      return buildString(digest.size * 2) {
        for (b in digest) {
          val hex = Integer.toHexString(b.toInt() and 0xFF)
          if (hex.length == 1) append('0')
          append(hex)
        }
      }
    }

    /**
     * Fast offline Unicode script language detector.
     * Falls back to [fallbackLang] for very short texts (<20 chars) without distinctive scripts.
     */
    fun detectLang(text: String, fallbackLang: String = "en"): String {
      val clean = text.trim()
      if (clean.isEmpty()) return fallbackLang
      var faCount = 0
      var ruCount = 0
      var jaCount = 0
      var koCount = 0
      var zhCount = 0
      var thCount = 0
      var hiCount = 0
      var heCount = 0
      var latinCount = 0

      for (ch in clean) {
        val code = ch.code
        when {
          code in 0x0600..0x06FF -> faCount++
          code in 0x0400..0x04FF -> ruCount++
          code in 0x3040..0x30FF -> jaCount++
          code in 0xAC00..0xD7AF -> koCount++
          code in 0x4E00..0x9FFF -> zhCount++
          code in 0x0E00..0x0E7F -> thCount++
          code in 0x0900..0x097F -> hiCount++
          code in 0x0590..0x05FF -> heCount++
          (ch in 'a'..'z') || (ch in 'A'..'Z') -> latinCount++
        }
      }

      // Japanese often mixes Kanji (4E00..9FFF) with Hiragana/Katakana (3040..30FF).
      if (jaCount > 0 && jaCount + zhCount >= faCount) return "ja"

      val scriptScores =
        listOf(
          "fa" to faCount,
          "ru" to ruCount,
          "ja" to jaCount,
          "ko" to koCount,
          "zh" to zhCount,
          "th" to thCount,
          "hi" to hiCount,
          "he" to heCount,
        )
      val best = scriptScores.maxByOrNull { it.second }
      if (best != null && best.second > 0 && best.second >= latinCount / 2) {
        return best.first
      }

      // Short text with no distinctive script falls back to the current conversation language.
      if (clean.length < 20 && best?.second == 0) {
        return fallbackLang.ifBlank { "en" }
      }
      return "en"
    }

    fun langDisplayNameFa(code: String?): String =
      when (code?.trim()?.lowercase()) {
        "fa" -> "فارسی"
        "en" -> "انگلیسی"
        "ja" -> "ژاپنی"
        "ru" -> "روسی"
        "ko" -> "کره‌ای"
        "zh" -> "چینی"
        "th" -> "تایلندی"
        "hi" -> "هندی"
        "he" -> "عبری"
        "ar" -> "عربی"
        "fr" -> "فرانسوی"
        "de" -> "آلمانی"
        "es" -> "اسپانیایی"
        else -> "انگلیسی"
      }
  }
}
