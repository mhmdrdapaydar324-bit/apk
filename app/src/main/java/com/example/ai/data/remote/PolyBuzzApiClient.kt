package com.example.ai.data.remote

import com.example.ai.data.local.AiCharacterEntity
import com.example.ai.data.local.HushyarCredentials
import java.io.IOException
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSource
import org.json.JSONArray
import org.json.JSONObject

class HushyarTokenExpiredException(
  message: String = "نشست منقضی شد. دوباره وارد شوید",
) : IOException(message)

class HushyarQuotaExceededException(
  message: String = "سهمیه جستجوی این حساب تمام شده. حساب جدید بسازید",
) : IOException(message)

class HushyarApiException(
  val errNo: Int,
  override val message: String,
) : IOException(message)

sealed class PolyBuzzSearchResult {
  data class Success(val characters: List<AiCharacterEntity>) : PolyBuzzSearchResult()
  data object QuotaExceeded : PolyBuzzSearchResult()
}

data class PolyBuzzNdjsonStep(
  val content: String = "",
  val errNo: Int = 0,
  val isCompleteObject: Boolean = false,
)

class PolyBuzzApiClient(
  private val apiClient: OkHttpClient = HushyarNetworkClient.apiClient,
  private val streamClient: OkHttpClient = HushyarNetworkClient.streamClient,
) {

  suspend fun search(
    credentials: HushyarCredentials,
    query: String,
    page: Int = 1,
    pageSize: Int = 12,
  ): PolyBuzzSearchResult = withContext(Dispatchers.IO) {
    val cleanQuery = query.trim()
    if (cleanQuery.isEmpty()) return@withContext PolyBuzzSearchResult.Success(emptyList())
    val safeSize = pageSize.coerceIn(1, 30)
    val payload =
      JSONObject()
        .put("query", cleanQuery)
        .put("page", page.coerceAtLeast(1))
        .put("pageSize", safeSize)
        .toString()
        .toRequestBody(JSON_MEDIA_TYPE)
    val request =
      Request.Builder()
        .url(URL_SEARCH)
        .post(payload)
        .applyCommonHeaders(credentials)
        .header("Content-Type", "application/json; charset=UTF-8")
        .build()

    val bodyText = executeText(apiClient, request)
    parseSearchResponse(bodyText)
  }

  suspend fun detailGuest(
    credentials: HushyarCredentials,
    secretSceneId: String,
  ): AiCharacterEntity = withContext(Dispatchers.IO) {
    val cleanId = secretSceneId.trim()
    require(cleanId.isNotEmpty()) { "شناسه شخصیت نامعتبر است" }
    val payload =
      JSONObject()
        .put("fevc", System.currentTimeMillis() / 1000L)
        .put("secretSceneId", cleanId)
        .toString()
        .toRequestBody(JSON_MEDIA_TYPE)
    val request =
      Request.Builder()
        .url(URL_DETAIL_GUEST)
        .post(payload)
        .applyCommonHeaders(credentials)
        .header("Content-Type", "application/json; charset=UTF-8")
        .build()

    val bodyText = executeText(apiClient, request)
    parseDetailResponse(bodyText, cleanId)
  }

  fun sendMessageStream(
    credentials: HushyarCredentials,
    secretSceneId: String,
    speechText: String,
    currentChatStyleId: Int,
  ): Flow<String> = flow {
    val trimmed = speechText.trim().take(MAX_SPEECH_LENGTH)
    if (trimmed.isEmpty()) throw IllegalArgumentException("متن پیام خالی است")
    val selectId = Random.nextLong(100_000_000_000L, 1_000_000_000_000L)
    val formBody =
      FormBody.Builder()
        .add("secretSceneId", secretSceneId.trim())
        .add("mediaType", "2")
        .add("speechText", trimmed)
        .add("needLive2D", "2")
        .add("currentChatStyleId", if (currentChatStyleId > 0) currentChatStyleId.toString() else "1")
        .add("selectId", selectId.toString())
        .build()

    val request =
      Request.Builder()
        .url(URL_MSG_BY_STREAM)
        .post(formBody)
        .applyCommonHeaders(credentials)
        .header("Accept", "application/json, text/plain, */*")
        .build()

    val call = streamClient.newCall(request)
    val response = awaitResponseCancellable(call)
    response.use { res ->
      if (!res.isSuccessful) {
        val code = res.code
        if (code == 401 || code == 403) throw HushyarTokenExpiredException()
        throw IOException("خطای ارتباط با سرور ($code)")
      }
      val source: BufferedSource = res.body?.source() ?: return@use
      val buffer = StringBuilder()
      while (currentCoroutineContext().isActive && !source.exhausted()) {
        val line =
          try {
            source.readUtf8Line()
          } catch (e: IOException) {
            if (!currentCoroutineContext().isActive || call.isCanceled()) break
            throw e
          } ?: break
        val step = feedNdjsonLine(buffer, line)
        if (!step.isCompleteObject) continue
        if (isTokenExpiredErrNo(step.errNo)) throw HushyarTokenExpiredException()
        if (step.errNo != 0 && step.content.isEmpty()) {
          throw HushyarApiException(step.errNo, "خطا در دریافت پاسخ (${step.errNo})")
        }
        if (step.content.isNotEmpty()) {
          emit(step.content)
        }
      }
      // Flush any trailing object without trailing newline
      if (buffer.isNotEmpty() && currentCoroutineContext().isActive) {
        val trailing = parseNdjsonObject(buffer.toString())
        if (trailing != null) {
          if (isTokenExpiredErrNo(trailing.errNo)) throw HushyarTokenExpiredException()
          if (trailing.content.isNotEmpty()) emit(trailing.content)
        }
      }
    }
  }.flowOn(Dispatchers.IO)

  suspend fun sendEmailCode(
    tourist: String,
    email: String,
  ): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      val formBody =
        FormBody.Builder()
          .add("email", email.trim())
          .add("appId", "speakmaster")
          .add("division", "1")
          .add("os", "pcweb")
          .build()
      val request =
        Request.Builder()
          .url(URL_SEND_EMAIL_CODE)
          .post(formBody)
          .header("Cookie", "poly_cuid=$tourist; polyai-locale=en; polyai-locale-key=5")
          .header("Origin", ORIGIN_POLYBUZZ)
          .header("Referer", "$ORIGIN_POLYBUZZ/")
          .header("User-Agent", HushyarNetworkClient.MOBILE_USER_AGENT)
          .header("Accept", "application/json, text/plain, */*")
          .build()

      val bodyText = executeText(apiClient, request)
      val json = JSONObject(bodyText)
      val errNo = json.optInt("errNo", json.optInt("code", 0))
      if (errNo != 0) {
        val msg = json.optString("errMsg").ifBlank { json.optString("msg").ifBlank { "ارسال کد تأیید ناموفق بود" } }
        throw HushyarApiException(errNo, msg)
      }
      Unit
    }
  }

  suspend fun emailLogin(
    tourist: String,
    email: String,
    code: String,
  ): Result<HushyarCredentials> = withContext(Dispatchers.IO) {
    runCatching {
      val formBody =
        FormBody.Builder()
          .add("email", email.trim())
          .add("code", code.trim())
          .add("appId", "speakmaster")
          .add("os", "pcweb")
          .build()
      val request =
        Request.Builder()
          .url(URL_EMAIL_LOGIN)
          .post(formBody)
          .header("Cookie", "poly_cuid=$tourist; polyai-locale=en; polyai-locale-key=5")
          .header("Origin", ORIGIN_POLYBUZZ)
          .header("Referer", "$ORIGIN_POLYBUZZ/")
          .header("User-Agent", HushyarNetworkClient.MOBILE_USER_AGENT)
          .header("Accept", "application/json, text/plain, */*")
          .build()

      val bodyText = executeText(apiClient, request)
      val json = JSONObject(bodyText)
      val errNo = json.optInt("errNo", json.optInt("code", 0))
      if (errNo != 0) {
        val msg = json.optString("errMsg").ifBlank { json.optString("msg").ifBlank { "کد تأیید نامعتبر است" } }
        throw HushyarApiException(errNo, msg)
      }
      val session = json.optJSONObject("data")?.optString("session").orEmpty().trim()
      if (session.isEmpty()) {
        throw IOException("توکن نشست در پاسخ یافت نشد")
      }
      HushyarCredentials(
        session = session,
        tourist = tourist,
        createdAt = System.currentTimeMillis(),
      )
    }
  }

  suspend fun validateToken(credentials: HushyarCredentials): Result<Unit> = runCatching {
    search(credentials = credentials, query = "a", page = 1, pageSize = 1)
    Unit
  }

  private fun Request.Builder.applyCommonHeaders(credentials: HushyarCredentials): Request.Builder {
    val cookie =
      "_ga=GA1.1.577808608.1732875854; poly_cuid=${credentials.tourist}; polyai-locale=en; " +
        "polyai-locale-key=5; client_viewport_width=393; __zs_cuid=dfd80cdab9453dcfe99cb76383f4ace8; " +
        "session=${credentials.session}; _ga_4W1CFQB47F=GS1.1.1732875853.1.1.1732876488.46.0.1304718841"
    return this
      .header("Cookie", cookie)
      .header("Cuid", credentials.tourist)
      .header("Origin", ORIGIN_POLYBUZZ)
      .header("Referer", "$ORIGIN_POLYBUZZ/")
      .header("User-Agent", HushyarNetworkClient.MOBILE_USER_AGENT)
      .header("X-LanguageID", "5")
      .header("X-LocalTimezone", "Asia/Tehran")
      .header("Accept-Language", "fa-IR,fa;q=0.9,en-US;q=0.8,en;q=0.7")
  }

  private suspend fun executeText(client: OkHttpClient, request: Request): String {
    val call = client.newCall(request)
    val response = awaitResponseCancellable(call)
    return response.use { res ->
      val text = res.body?.string().orEmpty()
      if (!res.isSuccessful) {
        if (res.code == 401 || res.code == 403) throw HushyarTokenExpiredException()
        val maybeErr = runCatching { JSONObject(text).optInt("errNo", 0) }.getOrDefault(0)
        if (isTokenExpiredErrNo(maybeErr)) throw HushyarTokenExpiredException()
        throw IOException("خطای ارتباط (${res.code})")
      }
      text
    }
  }

  private suspend fun awaitResponseCancellable(call: Call): Response =
    suspendCancellableCoroutine { cont ->
      cont.invokeOnCancellation { call.cancel() }
      call.enqueue(
        object : Callback {
          override fun onFailure(call: Call, e: IOException) {
            if (cont.isActive) cont.resumeWithException(e)
          }

          override fun onResponse(call: Call, response: Response) {
            if (cont.isActive) {
              cont.resume(response)
            } else {
              response.close()
            }
          }
        },
      )
    }

  companion object {
    const val ORIGIN_POLYBUZZ = "https://www.polybuzz.ai"
    const val URL_SEARCH = "https://api.polybuzz.ai/api/scene/search"
    const val URL_DETAIL_GUEST = "https://api.polybuzz.ai/api/scene/detailguest"
    const val URL_MSG_BY_STREAM = "https://api.polybuzz.ai/api/conversation/msgbystream"
    const val URL_SEND_EMAIL_CODE = "https://passport.polybuzz.ai/session/web/sendemailcode"
    const val URL_EMAIL_LOGIN = "https://passport.polybuzz.ai/session/web/emaillogin"

    const val ERR_TOKEN_EXPIRED_1 = 300000
    const val ERR_TOKEN_EXPIRED_2 = 310000
    const val MAX_SPEECH_LENGTH = 2000

    private val JSON_MEDIA_TYPE = "application/json; charset=UTF-8".toMediaType()

    val FEED_KEYWORD_POOL: List<String> = listOf(
      "a", "love", "anime", "fantasy", "girl", "boy", "school", "magic", "vampire", "wolf",
      "knight", "king", "queen", "princess", "pirate", "dragon", "demon", "angel", "teacher",
      "doctor", "detective", "mafia", "assassin", "hero", "villain", "robot", "alien", "fairy",
      "witch", "ghost", "soldier", "prince", "boss", "roommate", "neighbor", "classmate",
      "sister", "brother", "friend", "enemy", "adventure", "romance", "horror", "mystery",
      "historical", "weak",
    )

    fun generateTouristId(): String {
      val suffix = Random.nextInt(100_000, 1_000_000)
      return "tourist_${UUID.randomUUID()}-$suffix"
    }

    fun isTokenExpiredErrNo(errNo: Int): Boolean =
      errNo == ERR_TOKEN_EXPIRED_1 || errNo == ERR_TOKEN_EXPIRED_2

    fun extractSecretSceneIdFromInput(input: String): String? {
      val trimmed = input.trim()
      if (trimmed.isEmpty()) return null
      if (trimmed.contains("polybuzz.ai", ignoreCase = true) ||
        trimmed.contains("/character/chat/", ignoreCase = true)
      ) {
        val noQuery = trimmed.substringBefore('?').substringBefore('#').trimEnd('/')
        val segment = noQuery.substringAfterLast('/')
        if (segment.isBlank()) return null
        val candidate = if (segment.contains('-')) segment.substringAfterLast('-') else segment
        return candidate.takeIf { it.isNotBlank() && it.all { ch -> ch.isLetterOrDigit() || ch == '_' } }
      }
      return null
    }

    fun deduplicateCharactersById(
      existing: List<AiCharacterEntity>,
      incoming: List<AiCharacterEntity>,
    ): List<AiCharacterEntity> {
      val map = LinkedHashMap<String, AiCharacterEntity>(existing.size + incoming.size)
      for (item in existing) {
        if (item.secretSceneId.isNotBlank()) map[item.secretSceneId] = item
      }
      for (item in incoming) {
        if (item.secretSceneId.isNotBlank() && !map.containsKey(item.secretSceneId)) {
          map[item.secretSceneId] = item
        }
      }
      return map.values.toList()
    }

    fun feedNdjsonLine(buffer: StringBuilder, line: String): PolyBuzzNdjsonStep {
      if (line.isBlank()) return PolyBuzzNdjsonStep(isCompleteObject = false)
      buffer.append(line)
      val parsed = parseNdjsonObject(buffer.toString()) ?: return PolyBuzzNdjsonStep(isCompleteObject = false)
      buffer.clear()
      return parsed
    }

    fun parseNdjsonObject(rawJson: String): PolyBuzzNdjsonStep? {
      val obj = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
      val errNo = obj.optInt("errNo", 0)
      val content = obj.optString("content", "")
      return PolyBuzzNdjsonStep(
        content = content,
        errNo = errNo,
        isCompleteObject = true,
      )
    }

    fun parseSearchResponse(bodyText: String): PolyBuzzSearchResult {
      val root = runCatching { JSONObject(bodyText) }.getOrElse {
        throw IOException("پاسخ جستجو قابل خواندن نیست")
      }
      val errNo = root.optInt("errNo", 0)
      if (isTokenExpiredErrNo(errNo)) throw HushyarTokenExpiredException()
      val data = root.optJSONObject("data") ?: JSONObject()
      val list = data.optJSONArray("list") ?: JSONArray()
      val items = mutableListOf<AiCharacterEntity>()
      for (i in 0 until list.length()) {
        val obj = list.optJSONObject(i) ?: continue
        val id = obj.optString("secretSceneId").trim()
        if (id.isEmpty()) continue
        items.add(parseCharacterObject(obj, id))
      }
      val searchLimit = data.optBoolean("searchLimit", false)
      val searchCuidLimit = data.optBoolean("searchCuidLimit", false)
      val searchScenesNumLimit = data.optBoolean("searchScenesNumLimit", false)
      if (items.isEmpty() && (searchLimit || searchCuidLimit || searchScenesNumLimit)) {
        return PolyBuzzSearchResult.QuotaExceeded
      }
      if (errNo != 0 && items.isEmpty()) {
        val msg = root.optString("errMsg").ifBlank { "خطا در جستجو ($errNo)" }
        throw HushyarApiException(errNo, msg)
      }
      return PolyBuzzSearchResult.Success(deduplicateCharactersById(emptyList(), items))
    }

    fun parseDetailResponse(bodyText: String, fallbackId: String): AiCharacterEntity {
      val root = runCatching { JSONObject(bodyText) }.getOrElse {
        throw IOException("پاسخ جزئیات شخصیت قابل خواندن نیست")
      }
      val errNo = root.optInt("errNo", 0)
      if (isTokenExpiredErrNo(errNo)) throw HushyarTokenExpiredException()
      if (errNo != 0) {
        val msg = root.optString("errMsg").ifBlank { "دریافت جزئیات ناموفق بود ($errNo)" }
        throw HushyarApiException(errNo, msg)
      }
      val data = root.optJSONObject("data") ?: throw IOException("اطلاعات شخصیت یافت نشد")
      val id = data.optString("secretSceneId").trim().ifEmpty { fallbackId }
      return parseCharacterObject(data, id)
    }

    private fun parseCharacterObject(obj: JSONObject, secretSceneId: String): AiCharacterEntity {
      val avatar =
        HushyarNetworkClient.safeHttpUrlOrNull(
          obj.optString("chatbotAvatarUrl").ifBlank {
            obj.optString("sceneAvatarUrl").ifBlank {
              obj.optString("avatarUrl")
            }
          },
        )
      val cover = HushyarNetworkClient.safeHttpUrlOrNull(
        obj.optString("homeCoverUrl").ifBlank { obj.optString("coverUrl") },
      )
      val chatBg = HushyarNetworkClient.safeHttpUrlOrNull(
        obj.optString("conversationBackgroundImg").ifBlank { cover.orEmpty() },
      )
      val tagsArr = obj.optJSONArray("sceneTags") ?: obj.optJSONArray("tags")
      val normalizedTags = JSONArray()
      if (tagsArr != null) {
        for (i in 0 until tagsArr.length()) {
          val elem = tagsArr.opt(i)
          val tagStr =
            when (elem) {
              is JSONObject -> elem.optString("tagName").ifBlank { elem.optString("name") }
              else -> elem?.toString().orEmpty()
            }.trim()
          if (tagStr.isNotEmpty()) normalizedTags.put(tagStr)
        }
      }
      return AiCharacterEntity(
        secretSceneId = secretSceneId,
        sceneName = obj.optString("sceneName").trim().ifEmpty { obj.optString("oriSceneName").trim() }.ifEmpty { "شخصیت" },
        oriSceneName = obj.optString("oriSceneName").trim().takeIf { it.isNotEmpty() },
        brief = obj.optString("sceneBrief").ifBlank { obj.optString("brief") }.trim().takeIf { it.isNotEmpty() },
        avatarUrl = avatar,
        coverUrl = cover ?: avatar,
        chatBgUrl = chatBg,
        speechText = obj.optString("speechText").trim().takeIf { it.isNotEmpty() },
        tagsJson = normalizedTags.toString(),
        totalChatCnt = obj.optInt("totalChatCnt", 0),
        followedCnt = obj.optInt("followedCnt", 0),
        currentChatStyleId = obj.optInt("currentChatStyleId", 1).let { if (it > 0) it else 1 },
      )
    }

    fun parseTagsList(tagsJson: String): List<String> {
      if (tagsJson.isBlank() || tagsJson == "[]") return emptyList()
      return runCatching {
        val arr = JSONArray(tagsJson)
        buildList {
          for (i in 0 until arr.length()) {
            val s = arr.optString(i).trim()
            if (s.isNotEmpty()) add(s)
          }
        }
      }.getOrDefault(emptyList())
    }
  }
}
