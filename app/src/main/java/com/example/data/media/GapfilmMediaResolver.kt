package com.example.data.media

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class GapfilmResolvedMedia(
  val downloadUrl: String = "",
  val streamUrl: String = "",
  val subtitleUrl: String = "",
  val isVpnBlocked: Boolean = false,
  val errorMessage: String = "",
)

data class GapfilmLinkSpec(
  val contentId: Int,
  val season: Int = 0,
  val episode: Int = 0,
  val quality: Int = 0,
  val format: String = "", // "mp4" | "mkv" | ""
)

object GapfilmMediaResolver {
  private const val CORE_API = "https://core.gapfilm.ir"
  private const val BROWSER_UA =
    "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

  // Exact enum values from gapfilm.ir _app bundle:
  private const val FILE_TYPE_SUBTITLE = 3
  private const val FILE_TYPE_HLS = 7
  private const val FILE_TYPE_DOWNLOAD_MP4 = 9
  private const val FILE_TYPE_LIVE = 12
  private const val FILE_TYPE_DOWNLOAD_MKV = 16

  private val client: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(18, TimeUnit.SECONDS)
      .readTimeout(25, TimeUnit.SECONDS)
      .writeTimeout(15, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .build()
  }

  private val tokenLock = Any()
  @Volatile private var cachedGuestToken: String = ""
  @Volatile private var cachedGuestTokenExpiryMs: Long = 0L

  fun isGapfilmOrH3xRedirect(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val low = url.trim().lowercase()
    return Regex("""^https?://(?:www\.)?h3x\.ir/g/[sd]/""", RegexOption.IGNORE_CASE).containsMatchIn(low) ||
      Regex("""^https?://(?:[a-z0-9-]+\.)?gapfilm\.ir/(?:download|stream)/""", RegexOption.IGNORE_CASE).containsMatchIn(low)
  }

  fun parseSpecFromUrlOrHtml(url: String, html: String? = null): GapfilmLinkSpec? {
    // 1) h3x.ir/g/d/{contentId}/{season}/{episode}/{quality}.{ext}  (series)
    Regex("""h3x\.ir/g/[sd]/(\d+)/(\d+)/(\d+)/(\d+)\.(mp4|mkv)""", RegexOption.IGNORE_CASE)
      .find(url)
      ?.let { m ->
        return GapfilmLinkSpec(
          contentId = m.groupValues[1].toIntOrNull() ?: return null,
          season = m.groupValues[2].toIntOrNull() ?: 0,
          episode = m.groupValues[3].toIntOrNull() ?: 0,
          quality = m.groupValues[4].toIntOrNull() ?: 0,
          format = m.groupValues[5].lowercase(),
        )
      }
    // 2) h3x.ir/g/d/{contentId}/{quality}.{ext}  (movie)
    Regex("""h3x\.ir/g/[sd]/(\d+)/(\d+)\.(mp4|mkv)""", RegexOption.IGNORE_CASE)
      .find(url)
      ?.let { m ->
        return GapfilmLinkSpec(
          contentId = m.groupValues[1].toIntOrNull() ?: return null,
          season = 0,
          episode = 0,
          quality = m.groupValues[2].toIntOrNull() ?: 0,
          format = m.groupValues[3].lowercase(),
        )
      }
    // 3) gapfilm.ir/download/{agent}/{contentId}?season=..&episode=..&format=..&quality=..
    if (url.contains("gapfilm.ir/", ignoreCase = true)) {
      val uri = runCatching { Uri.parse(url) }.getOrNull()
      val segs = uri?.pathSegments.orEmpty()
      val idFromPath = segs.lastOrNull { it.all(Char::isDigit) }?.toIntOrNull()
      if (idFromPath != null && idFromPath > 0) {
        return GapfilmLinkSpec(
          contentId = idFromPath,
          season = uri?.getQueryParameter("season")?.toIntOrNull() ?: 0,
          episode = uri?.getQueryParameter("episode")?.toIntOrNull() ?: 0,
          quality = uri?.getQueryParameter("quality")?.toIntOrNull() ?: 0,
          format = uri?.getQueryParameter("format")?.lowercase().orEmpty(),
        )
      }
    }
    // 4) Fallback: extract from Next.js __NEXT_DATA__ script on redirected HTML page
    if (!html.isNullOrBlank() && html.contains("__NEXT_DATA__")) {
      val jsonText = Regex("""<script[^>]*id="__NEXT_DATA__"[^>]*>([\s\S]*?)</script>""", RegexOption.IGNORE_CASE)
        .find(html)?.groupValues?.getOrNull(1)
      if (!jsonText.isNullOrBlank()) {
        runCatching {
          val q = JSONObject(jsonText).optJSONObject("query") ?: return@runCatching null
          val cid = q.optString("contentId").toIntOrNull()
            ?: q.optString("agent").toIntOrNull()
            ?: return@runCatching null
          return GapfilmLinkSpec(
            contentId = cid,
            season = q.optString("season").toIntOrNull() ?: 0,
            episode = q.optString("episode").toIntOrNull() ?: 0,
            quality = q.optString("quality").toIntOrNull() ?: 0,
            format = q.optString("format").lowercase(),
          )
        }
      }
    }
    return null
  }

  private fun fetchGuestToken(forceRefresh: Boolean = false): String {
    val now = System.currentTimeMillis()
    if (!forceRefresh && cachedGuestToken.isNotBlank() && now < cachedGuestTokenExpiryMs) {
      return cachedGuestToken
    }
    synchronized(tokenLock) {
      val now2 = System.currentTimeMillis()
      if (!forceRefresh && cachedGuestToken.isNotBlank() && now2 < cachedGuestTokenExpiryMs) {
        return cachedGuestToken
      }
      val payload = JSONObject().apply {
        put("SourcePlatform", "website")
        put("SourcePlatformAgentType", "chrome")
        put("SourcePlatformVersion", "131.0")
      }.toString()
      val deviceKey = "Android-Chrome-131"
      val req = Request.Builder()
        .url("$CORE_API/api/v3.1/Account/LoginGuest")
        .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
        .header("User-Agent", BROWSER_UA)
        .header("Accept", "application/json")
        .header("Accept-Language", "fa")
        .header("Origin", "https://www.gapfilm.ir")
        .header("Referer", "https://www.gapfilm.ir/")
        .header("SourceChannel", "GF_WEBSITE")
        .header("OS", "Android")
        .header("OsVersion", "14")
        .header("AndroidId", deviceKey)
        .header("AdvertiseId", deviceKey)
        .header("DeviceModel", deviceKey)
        .build()
      val token = runCatching {
        client.newCall(req).execute().use { res ->
          val body = res.body?.string().orEmpty()
          if (!res.isSuccessful || body.isBlank()) return@use ""
          val j = JSONObject(body)
          if (j.optInt("Code", 0) != 1) return@use ""
          val data = j.optJSONObject("Data") ?: return@use ""
          data.optString("Token").trim().takeIf { it.isNotBlank() && !it.equals("null", true) }.orEmpty()
        }
      }.getOrDefault("")
      if (token.isNotBlank()) {
        cachedGuestToken = token
        cachedGuestTokenExpiryMs = System.currentTimeMillis() + 12L * 60L * 1000L
      }
      return token
    }
  }

  suspend fun resolve(
    url: String,
    htmlHint: String? = null,
  ): GapfilmResolvedMedia? = withContext(Dispatchers.IO) {
    // If direct parse fails on h3x.ir short link, follow redirect once to get final gapfilm URL
    var spec = parseSpecFromUrlOrHtml(url, htmlHint)
    if (spec == null && url.contains("h3x.ir/", ignoreCase = true)) {
      val probed = runCatching {
        val r = Request.Builder().url(url).header("User-Agent", BROWSER_UA).build()
        client.newCall(r).execute().use { resp ->
          val finalU = resp.request.url.toString()
          val snippet = if (HtmlVideoUrlResolver.isHtmlContentType(resp.header("Content-Type"))) {
            resp.body?.string()?.take(32 * 1024).orEmpty()
          } else ""
          finalU to snippet
        }
      }.getOrNull()
      if (probed != null) {
        spec = parseSpecFromUrlOrHtml(probed.first, probed.second)
      }
    }
    if (spec == null) return@withContext null

    val token = fetchGuestToken(forceRefresh = false)
    val apiUrl = "$CORE_API/api/v4/Content/GetContentAttachments?Id=${spec.contentId}&seasonId=${spec.season}&generateLink=true"

    fun callAttachments(authToken: String): Pair<Int, String> {
      val rb = Request.Builder()
        .url(apiUrl)
        .header("User-Agent", BROWSER_UA)
        .header("Accept", "application/json")
        .header("Accept-Language", "fa")
        .header("Origin", "https://www.gapfilm.ir")
        .header("Referer", "https://www.gapfilm.ir/")
        .header("SourceChannel", "GF_WEBSITE")
        .header("SourceEnvironment", "Website")
      if (authToken.isNotBlank()) {
        rb.header("Authorization", "bearer $authToken")
        rb.header("SourceChannelUser", "GF_WEBSITE")
      }
      return runCatching {
        client.newCall(rb.build()).execute().use { res ->
          res.code to res.body?.string().orEmpty()
        }
      }.getOrDefault(-1 to "")
    }

    var (httpCode, rawBody) = callAttachments(token)
    if ((httpCode == 401 || httpCode == 403) && token.isNotBlank()) {
      val fresh = fetchGuestToken(forceRefresh = true)
      if (fresh.isNotBlank()) {
        val retry = callAttachments(fresh)
        httpCode = retry.first
        rawBody = retry.second
      }
    }
    if (rawBody.isBlank()) return@withContext null

    val root = runCatching { JSONObject(rawBody) }.getOrNull() ?: return@withContext null
    val msg = root.optString("Message").trim()
    val code = root.optInt("Code", 0)
    if (code == 121 || msg.contains("VPN", ignoreCase = true)) {
      return@withContext GapfilmResolvedMedia(
        isVpnBlocked = true,
        errorMessage = "فیلترشکن شما روشن است؛ برای دانلود و پخش از HexDL لطفاً VPN را خاموش کنید.",
      )
    }
    val result = root.optJSONObject("Result") ?: return@withContext GapfilmResolvedMedia(
      errorMessage = msg.takeIf { it.isNotBlank() && !it.equals("null", true) }
        ?: "فایل این قسمت از سرور واسط در دسترس نیست.",
    )
    val attachments = result.optJSONArray("Attachments") ?: return@withContext null
    if (attachments.length() == 0) return@withContext null

    // Find matching episode (or first attachment for movies)
    var chosen: JSONObject? = null
    if (spec.episode > 0) {
      for (i in 0 until attachments.length()) {
        val item = attachments.optJSONObject(i) ?: continue
        if (item.optInt("EpisodeNo", -1) == spec.episode) {
          chosen = item
          break
        }
      }
    }
    if (chosen == null) chosen = attachments.optJSONObject(0) ?: return@withContext null

    val files = chosen.optJSONArray("Files") ?: return@withContext null
    data class DlCand(val type: String, val quality: Int, val url: String)
    val dlCandidates = mutableListOf<DlCand>()
    var hlsUrl = ""
    var subtitleUrl = ""

    for (i in 0 until files.length()) {
      val f = files.optJSONObject(i) ?: continue
      val path = f.optString("Path").trim()
      if (!path.startsWith("http", ignoreCase = true)) continue
      when (f.optInt("Type", -1)) {
        FILE_TYPE_HLS, FILE_TYPE_LIVE -> {
          if (hlsUrl.isBlank()) {
            hlsUrl = if (token.isNotBlank() && !path.contains("token=", ignoreCase = true)) {
              val sep = if (path.contains("?")) "&" else "?"
              "$path${sep}token=${Uri.encode(token)}"
            } else {
              path
            }
          }
        }
        FILE_TYPE_DOWNLOAD_MP4 -> dlCandidates.add(DlCand("mp4", f.optInt("Quality", 0), path))
        FILE_TYPE_DOWNLOAD_MKV -> dlCandidates.add(DlCand("mkv", f.optInt("Quality", 0), path))
        FILE_TYPE_SUBTITLE -> if (subtitleUrl.isBlank()) subtitleUrl = path
      }
    }

    // Pick best matching download (exact format+quality -> exact quality -> preferred format -> highest quality)
    val bestDownload =
      dlCandidates.firstOrNull { (spec.format.isBlank() || it.type == spec.format) && (spec.quality <= 0 || it.quality == spec.quality) }?.url
        ?: dlCandidates.firstOrNull { spec.quality > 0 && it.quality == spec.quality }?.url
        ?: dlCandidates.firstOrNull { spec.format.isNotBlank() && it.type == spec.format }?.url
        ?: dlCandidates.sortedByDescending { it.quality }.firstOrNull()?.url
        ?: ""

    val bestStream = hlsUrl.ifBlank {
      dlCandidates.firstOrNull { it.type == "mp4" }?.url ?: bestDownload
    }

    if (bestDownload.isBlank() && bestStream.isBlank()) return@withContext null
    GapfilmResolvedMedia(
      downloadUrl = bestDownload,
      streamUrl = bestStream,
      subtitleUrl = subtitleUrl,
      isVpnBlocked = false,
    )
  }
}
