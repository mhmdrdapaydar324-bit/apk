# پرامپت جراحی رفع قطعی دانلود و پخش آنلاین `💎 HexDL` — نسخه `v4.8.3` (`versionCode = 483`)

> **مبنای سورس:** ریپوزیتوری `https://github.com/mhmdrdapaydar324-bit/apk` روی کامیت فعلی `860a28f` (`v4.8.2`, `versionCode = 482`).
> **الزام ثابت کاربری (مهم):** در هیچ جای رابط کاربری (UI) عباراتی که به استخراج روی گوشی/دستگاه کاربر یا فشار روی هاست اشاره کنند نمایش ندهید.

---

## ریشه‌یابی دقیق (بر اساس تحلیل سورس زنده HexDL و گپ‌فیلم در دسامبر ۲۰۲۶)

در نسخه `v4.8.2` (`860a28f`) پنج علت ریشه‌ای هم‌زمان باعث شکست دانلود و پخش آنلاین `💎 HexDL` می‌شدند:

1. **باگ مرگبار بازگشایی باکس دانلود (`OnDeviceAnimeEngine.kt:602`):**
   اندپوینت `POST https://hexdl.com/account-api/v1/access/{postId}/` از `wp_send_json_success(...)` می‌آید و JSON را داخل آبجکت `data` برمی‌گرداند:
   `{"success": true, "data": {"allowed": true, "download_html": "...", "hero_html": "..."}}`
   کد فعلی روی ریشه `j` فقط `j.optBoolean("allowed", false)` را می‌خواند که **همیشه `false` بود** و `download_html` هرگز باز نمی‌شد! علاوه بر این، بسیاری از صفحات کش‌شده با `hexbox--restricted` یا `hc-movie-gate-wrap` لود می‌شوند و اندپوینت جایگزین رسمی `POST /wp-json/hexpro/v1/cinema-access/v2/{postId}` نیز وجود دارد.
2. **لینک‌های `h3x.ir/g/d/...` و `h3x.ir/g/s/...` (لینک‌های ریدایرکت گپ‌فیلم در HexDL):**
   بخش زیادی از لینک‌های دوبله/زیرنویس HexDL ظاهراً با `.mp4`/`.mkv` تمام می‌شوند (مثل `https://h3x.ir/g/d/23587/3/23/4.mp4`) اما در عمل `302 Redirect` می‌شوند به صفحه Next.js سایت گپ‌فیلم:
   `https://www.gapfilm.ir/download/HEXDL/23587?season=3&episode=23&format=mp4&quality=4&src=GF_AG_HEXDL_...`
   آن صفحه HTML خالی (`<div id="__next"></div>`) است و دانلود را از طریق دو API رسمی گپ‌فیلم (`POST core.gapfilm.ir/api/v3.1/Account/LoginGuest` + `GET core.gapfilm.ir/api/v4/Content/GetContentAttachments?Id=...&seasonId=...&generateLink=true`) می‌گیرد! تاکنون نه `CardinalDownloadManager` و نه `ExoPlayer` نمی‌توانستند این لینک‌ها را به فایل مستقیم `.mp4`/`.mkv` یا استریم `.m3u8` تبدیل کنند.
3. **باگ هدرهای دانلود روی سرورهای مستقیم HexDL (`h3x.ir/s7/...`, `hub.hxdl.ir/...`, `dl*.hxdl.ir/...` / باکسرا):**
   - `CardinalDownloadManager.kt:399` روی درخواست `GET` دانلود فایل هدر `Origin: https://hexdl.com` می‌فرستاد که برخی CDNها/سرورهای باکسرا آن را با `403` یا صفحه خطا رد می‌کنند.
   - در خط `448` هنگام دریافت `403` وقتی `currentReferer` **پُر** بود (از `AnimeDetailOverlay` پاس داده شده بود)، هیچ retry **بدون `Referer`** انجام نمی‌شد!
   - دامنه‌های واقعی HexDL (`h3x.ir`, `hxdl.ir`, `hexdownload`) در `hexdlDownloadHostRe` در `OnDeviceAnimeParsers.kt:1963` وجود نداشتند و `ext` نام فایل در `AnimeDetailOverlay.kt:987` می‌توانست به جای `mp4` پسوند دامنه (`.ir`/`.com`) بگیرد.
4. **چهار باگ در پخش آنلاین `resolveHexdlPlayback` (`OnDeviceAnimeEngine.kt:858`):**
   - فیلد مستقیم `player.url` (در سورس واقعی `host.js`: `String(o.url || "").trim()`) خوانده نمی‌شد.
   - زیرنویس واقعی HexDL در کلید `subtitle_vtt` است (نه `subtitles`/`tracks`).
   - اگر سرور منبع `gapfilm.ir` یا `h3x.ir/g/d/...` یا `protocol == "external"` برمی‌گرداند، مستقیم تحویل ExoPlayer می‌شد و پخش خطا می‌داد (در حالی که باید با `GapfilmMediaResolver` تبدیل به HLS/MP4 واقعی شود یا به منبع بعدی برود).
   - برای `upera.tv` پارامتر `?ref=` از `player.source_page` اضافه نمی‌شد.
   - نبود fallback به `POST` استاندارد (بدون `X-HexDL-iOS-VLC: 1`), نبود fallback به `variant = "auto"`, نبود fallback به اندپوینت رسمی `GET /wp-json/hexpro/v1/cinema-player/v1/titles/{postId}/playback/{season}/{episode}/{variant}`, و استخراج نشدن دکمه‌های پخش فیلم سینمایی از `#hex-cinema-web-player-config` (`movieChoices`) و `<button data-hex-cinema-player>`.
5. **باگ‌های پلیر و WebView (`AnimeDetailOverlay.kt`, `AnimeHubViewModel.kt`, `AnimeVideoPlayerDialog.kt`, `CardinalMediaWebViewDialog.kt`):**
   - در `AnimeDetailOverlay`, `firstPlayableStream` و `quickPlayStream` و کلیک روی دکمه پخش یک ردیف دانلود `h3x.ir/g/d/...` آن را مستقیم به عنوان `"video"` می‌فرستادند داخل ExoPlayer (بدون عبور از `GapfilmMediaResolver` و با `activePlayerWatchUrl = ""`).
   - در `AnimeVideoPlayerDialog.kt`, زیرنویس `.srt` اشتباهاً با `MimeTypes.TEXT_VTT` لود می‌شد و `User-Agent` شامل پسوند غیرمرورگری `Cardinal/4.8` بود.
   - در `CardinalMediaWebViewDialog.kt:314`, `setDownloadListener` پارامتر `downloadUrl` را نادیده می‌گرفت (`_, _, _, _, _`) و در `AnimeHomeScreen.kt:470` مقدار `onStartDownload = null` پاس داده شده بود، در نتیجه حتی دانلود از داخل WebView هم کار نمی‌کرد!

---

## تغییرات دقیق فایل‌به‌فایل

### فایل ۱: `app/build.gradle.kts` (خطوط `19–20`)
- `versionCode = 483`
- `versionName = "4.8.3"`

---

### فایل ۲: `app/src/main/java/com/example/data/anime/AnimeSiteHelpers.kt` (بعد از خط `384`)

هلپرهای تشخیص لینک‌های گپ‌فیلم و سرورهای دانلود واقعی HexDL را اضافه کنید:

```kotlin
fun isHexdlGapfilmRedirectUrl(rawUrl: String): Boolean {
  if (rawUrl.isBlank()) return false
  val low = rawUrl.trim().lowercase()
  return Regex("""^https?://(?:www\.)?h3x\.ir/g/[sd]/""", RegexOption.IGNORE_CASE).containsMatchIn(low) ||
    Regex("""^https?://(?:[a-z0-9-]+\.)?gapfilm\.ir/(?:download|stream)/""", RegexOption.IGNORE_CASE).containsMatchIn(low)
}

fun isHexdlDirectMediaHost(rawUrl: String): Boolean {
  if (rawUrl.isBlank()) return false
  val low = rawUrl.trim().lowercase()
  return Regex("""^https?://(?:[a-z0-9-]+\.)?(?:hxdl\.ir|h3x\.ir|hexdl\.com|hexdownload\.[a-z]+|upera\.tv)/""", RegexOption.IGNORE_CASE)
    .containsMatchIn(low)
}

fun safeVideoFileExtension(url: String, fallback: String = "mp4"): String {
  val path = url.substringBefore('#').substringBefore('?')
  val lastSeg = path.substringAfterLast('/', "")
  if (!lastSeg.contains('.')) return fallback
  val ext = lastSeg.substringAfterLast('.', "").lowercase()
  return if (ext in setOf("mp4", "mkv", "avi", "mov", "webm", "m4v", "zip", "rar", "srt", "vtt")) ext else fallback
}
```

---

### فایل ۳ (جدید): `app/src/main/java/com/example/data/media/GapfilmMediaResolver.kt`

این فایل سبک و رسمی را ایجاد کنید تا هر URL از نوع `https://h3x.ir/g/d/{id}/{season}/{ep}/{q}.{ext}`، `https://h3x.ir/g/s/...` یا `https://www.gapfilm.ir/download/HEXDL/{id}?season=...&episode=...&format=...&quality=...` (و یا HTML ریدایرکت‌شده شامل `__NEXT_DATA__` گپ‌فیلم) را دقیقاً با همان فلو رسمی چانک JS سایت گپ‌فیلم (`LoginGuest` + `GetContentAttachments`) به لینک مستقیم `.mp4`/`.mkv` (برای دانلود) و `.m3u8`/`.mp4` + زیرنویس (برای پخش آنلاین) تبدیل کند:

```kotlin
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
```

---

### فایل ۴: `app/src/main/java/com/example/data/anime/OnDeviceAnimeParsers.kt` (`parseHexdlDetail`, خطوط `1905–2085`)

1. **افزودن دامنه‌های واقعی HexDL به `hexdlDownloadHostRe` (خط `1963`):**
   ```kotlin
   val hexdlDownloadHostRe = Regex(
     """/dl/|/download/|dl\.hexdl|s\d+\.hexdl|hxdl\.ir|h3x\.ir|hexdownload\.|upera\.tv""",
     RegexOption.IGNORE_CASE,
   )
   ```
   - همچنین در Pass 1، به جای آنکه فقط لینک‌های دارای `.mkv`/`.mp4` قبول شوند، اگر `inDownloadBox` برقرار بود و `hexdlDownloadHostRe.containsMatchIn(href)` بود (و `/player/`, `.apk`, `/Trailer/`, `trailer.mp4` نبود) قبول شود.
   - برای `subType` در Pass 1 علاوه بر `variant=dub`/`variant=sub`، مسیر `h3x.ir/g/d/` را `"دوبله فارسی"` و `h3x.ir/g/s/` را `"زیرنویس فارسی"` تشخیص دهید.

2. **استخراج دکمه‌های `<button data-hex-cinema-player>` و `movieChoices` در Pass 2 (بعد از خط `2065`):**
   - بسیاری از فیلم‌های سینمایی HexDL (مثل `attack-on-titan-the-last-attack-2024-anime`) اصلاً `<a href="/player/...">` ندارند و فقط `#hex-cinema-web-player-config` (حاوی `"postId"` و `"movieChoices":{"available_variants":[...]}`) یا دکمه‌های `[data-hex-cinema-player]` دارند!
   - این بخش را دقیقاً بعد از حلقه Pass 2 (`for (a in doc.select("a[href]"))`) اضافه کنید:
     ```kotlin
     // Pass 2B: Extract <button data-hex-cinema-player> & #hex-cinema-web-player-config movieChoices
     val configJson = doc.selectFirst("#hex-cinema-web-player-config")?.data()?.trim().orEmpty()
     val configObj = runCatching { if (configJson.startsWith("{")) org.json.JSONObject(configJson) else null }.getOrNull()
     val configPostId = configObj?.optInt("postId", 0)?.takeIf { it > 0 }
       ?: doc.selectFirst("[data-hex-access-root][data-post-id]")?.attr("data-post-id")?.toIntOrNull()
       ?: 0

     for (btn in doc.select("[data-hex-cinema-player]")) {
       val pid = btn.attr("data-post-id").toIntOrNull() ?: configPostId
       if (pid <= 0) continue
       val sNum = btn.attr("data-season").toIntOrNull() ?: 0
       val eNum = btn.attr("data-episode").toIntOrNull() ?: 0
       val variant = btn.attr("data-variant").trim().lowercase().takeIf { it in setOf("sub", "dub", "original") } ?: "auto"
       val relId = btn.attr("data-release-id").trim()
       val builtUrl = buildString {
         append("https://hexdl.com/player/").append(pid).append("/?")
         append("season=").append(sNum)
         append("&episode=").append(eNum)
         if (variant != "auto") append("&variant=").append(variant)
         if (relId.isNotBlank()) append("&release_id=").append(Uri.encode(relId))
       }
       if (!seenSt.add(builtUrl)) continue
       val effectiveSeason = if (sNum > 0) sNum else 1
       val variantTag = when (variant) {
         "dub" -> " (دوبله فارسی)"
         "sub" -> " (زیرنویس فارسی)"
         else -> ""
       }
       val sLabel = AnimeSiteHelpers.seasonLabel(effectiveSeason)
       val eLabel = AnimeSiteHelpers.episodeLabel(eNum)
       streams.add(
         AnimeStreamLink(
           label = "$sLabel • $eLabel — پخش آنلاین$variantTag",
           quality = "HD",
           season = effectiveSeason,
           seasonLabel = sLabel,
           episode = eNum,
           episodeLabel = eLabel,
           thumbnail = poster,
           url = builtUrl,
           playerType = "hexdl_external",
         )
       )
     }

     // If movie page has movieChoices in config and no player streams were extracted yet:
     if (streams.isEmpty() && configPostId > 0) {
       val movieChoices = configObj?.optJSONObject("movieChoices")
       val variantsArr = movieChoices?.optJSONArray("available_variants")
       val variants = mutableListOf<String>()
       if (variantsArr != null) {
         for (i in 0 until variantsArr.length()) {
           val v = variantsArr.optString(i).trim().lowercase()
           if (v in setOf("sub", "dub", "original")) variants.add(v)
         }
       }
       if (variants.isEmpty() && movieChoices != null) {
         val defV = movieChoices.optString("default_variant").trim().lowercase()
         if (defV in setOf("sub", "dub", "original")) variants.add(defV)
       }
       variants.distinct().forEach { variant ->
         val builtUrl = "https://hexdl.com/player/$configPostId/?season=0&episode=0&variant=$variant"
         if (seenSt.add(builtUrl)) {
           val variantTag = when (variant) {
             "dub" -> " (دوبله فارسی)"
             "sub" -> " (زیرنویس فارسی)"
             else -> ""
           }
           streams.add(
             AnimeStreamLink(
               label = "پخش آنلاین نسخه کامل$variantTag",
               quality = "HD",
               season = 1,
               seasonLabel = AnimeSiteHelpers.seasonLabel(1),
               episode = 0,
               episodeLabel = AnimeSiteHelpers.episodeLabel(0),
               thumbnail = poster,
               url = builtUrl,
               playerType = "hexdl_external",
             )
           )
         }
       }
     }
     ```

---

### فایل ۵: `app/src/main/java/com/example/data/anime/OnDeviceAnimeEngine.kt`

1. **آپدیت نسخه کش دیسک (خط `57`) و افزودن `CookieJar` سبک در `client` (خط `67`):**
   - `DISK_CACHE_DIR_NAME = "cardinal_anime_cache_v483"` (برای بی‌اعتبار کردن کش صفحه‌های قفل‌شده `v4.8.2`!).
   - یک `CookieJar` درون‌حافظه‌ای سبک به `client` اضافه کنید تا کوکی‌های سشن مهمان `hexdl.com` بین درخواست صفحه، `access-gate` و `cinema-player` حفظ شوند.

2. **اصلاح کامل بازگشایی باکس دانلود HexDL در `fetchDetail` (جایگزین خطوط `583–615`):**
   - اصلاح خواندن `val dataObj = j.optJSONObject("data") ?: j`!
   - خواندن دقیق `postId` از `#hex-cinema-web-player-config` -> `[data-hex-access-root]` -> `data-post-id`.
   - اجرا زمانی که `parsed.downloads.isEmpty()` **یا** HTML حاوی `hexbox--restricted` / `data-access-state="blocked"` / `hc-movie-gate-wrap` باشد!
   - امتحان دو اندپوینت رسمی به ترتیب:
     1. `POST https://hexdl.com/account-api/v1/access/$postId/?hex_access_request=${System.currentTimeMillis()}` (هدر `X-HexPro-Access-Check: 4`)
     2. در صورت خالی بودن: `POST https://hexdl.com/wp-json/hexpro/v1/cinema-access/v2/$postId` (هدر `X-HexPro-Access-Check: 4`)
   - الحاق هر دو فیلد `download_html` و `hero_html` به HTML اولیه و پارس مجدد!
   ```kotlin
   val needsHexdlUnlock = site.siteKey.equals("hexdl", ignoreCase = true) && (
     parsed.downloads.isEmpty() ||
       html.contains("hexbox--restricted", ignoreCase = true) ||
       html.contains("hc-movie-gate-wrap", ignoreCase = true) ||
       html.contains("""data-access-state="blocked"""", ignoreCase = true)
     )
   if (needsHexdlUnlock) {
     val postId = Regex(""""postId"\s*:\s*(\d+)""", RegexOption.IGNORE_CASE).find(html)?.groupValues?.getOrNull(1)
       ?: Regex("""data-hex-access-root[^>]*data-post-id="(\d+)""", RegexOption.IGNORE_CASE).find(html)?.groupValues?.getOrNull(1)
       ?: Regex("""data-post-id="(\d+)""", RegexOption.IGNORE_CASE).find(html)?.groupValues?.getOrNull(1)
       ?: ""
     if (postId.isNotBlank()) {
       val endpoints = listOf(
         "https://hexdl.com/account-api/v1/access/$postId/?hex_access_request=${System.currentTimeMillis()}",
         "https://hexdl.com/wp-json/hexpro/v1/cinema-access/v2/$postId",
       )
       var unlockedChunk = ""
       for (ep in endpoints) {
         val chunk = runCatching {
           val unlockReq = Request.Builder()
             .url(ep)
             .post("".toRequestBody(null))
             .header("User-Agent", CHROME_UA)
             .header("Accept", "application/json")
             .header("Accept-Language", "fa-IR,fa;q=0.9,en-US;q=0.8")
             .header("X-HexPro-Access-Check", "4")
             .header("Referer", url)
             .header("Origin", "https://hexdl.com")
             .build()
           client.newCall(unlockReq).execute().use { res ->
             val body = res.body?.string().orEmpty()
             if (!res.isSuccessful || body.isBlank()) return@use ""
             val root = JSONObject(body)
             // CRITICAL FIX: HexDL wraps response inside wp_send_json_success `data` object!
             val dataObj = root.optJSONObject("data") ?: root
             if (dataObj.optBoolean("allowed", false)) {
               val dlHtml = dataObj.optString("download_html").takeIf { it.isNotBlank() && !it.equals("null", true) }.orEmpty()
               val heroHtml = dataObj.optString("hero_html").takeIf { it.isNotBlank() && !it.equals("null", true) }.orEmpty()
               "$heroHtml\n$dlHtml".trim()
             } else {
               ""
             }
           }
         }.getOrDefault("")
         if (chunk.isNotBlank()) {
           unlockedChunk = chunk
           break
         }
       }
       if (unlockedChunk.isNotBlank()) {
         val reparsed = OnDeviceAnimeParsers.parseDetail(site, url, "$html\n$unlockedChunk")
         if (reparsed.downloads.size >= parsed.downloads.size || reparsed.streams.size > parsed.streams.size) {
           parsed = reparsed
         }
       }
     }
   }
   ```

3. **بازنویسی کامل و ضدگلوله‌ی `resolveHexdlPlayback` (جایگزین خطوط `858–957`):**
   - خواندن `player.url` (علاوه بر `primary`, `sources`, `fallback_sources`)!
   - خواندن زیرنویس واقعی از `subtitle_vtt` (روی منبع و روی `playerObj`)!
   - اضافه کردن `?ref=` برای `upera.tv` از روی `playerObj.optString("source_page")` (مطابق تابع `Z()` در `host.js`)!
   - فیلتر کردن منابع `protocol == "external"` / `action == "browser_open"` و تبدیل خودکار منابع `gapfilm.ir` / `h3x.ir/g/[sd]/` با `GapfilmMediaResolver.resolve(...)`!
   - ۴ مرحله fallback تمیز:
     1. `POST /wp-json/hexpro/v1/cinema-player/v1/$postId/playback` (هدرهای وب‌پلیر استاندارد)
     2. `POST /wp-json/hexpro/v1/cinema-player/v1/$postId/playback` با هدر `X-HexDL-iOS-VLC: 1`
     3. اگر `variant != "auto"` بود: تکرار `POST` با `variant = "auto"`
     4. اندپوینت رسمی `GET /wp-json/hexpro/v1/cinema-player/v1/titles/$postId/playback/$season/$episode/$variant`
   ```kotlin
   private fun appendUperaRefIfNeeded(rawUrl: String, sourcePage: String): String {
     if (!rawUrl.contains("upera.tv", ignoreCase = true) || rawUrl.contains("ref=", ignoreCase = true)) return rawUrl
     if (!sourcePage.contains("upera.tv", ignoreCase = true)) return rawUrl
     val refVal = runCatching { Uri.parse(sourcePage).getQueryParameter("ref") }.getOrNull()
     if (refVal.isNullOrBlank()) return rawUrl
     val sep = if (rawUrl.contains("?")) "&" else "?"
     return "$rawUrl${sep}ref=${Uri.encode(refVal)}"
   }

   suspend fun resolveHexdlPlayback(
     playerUrl: String,
     pageUrl: String,
   ): ResolvedHexdlPlayback? = withContext(Dispatchers.IO) {
     val cleanUrl = AnimeSiteHelpers.decodeHtmlEntitiesInUrl(playerUrl)
     if (com.example.data.media.GapfilmMediaResolver.isGapfilmOrH3xRedirect(cleanUrl)) {
       val gf = com.example.data.media.GapfilmMediaResolver.resolve(cleanUrl)
       if (gf != null) {
         if (gf.isVpnBlocked) return@withContext ResolvedHexdlPlayback(streamUrl = "", isGeoBlocked = true)
         val u = gf.streamUrl.ifBlank { gf.downloadUrl }
         if (u.isNotBlank()) {
           return@withContext ResolvedHexdlPlayback(
             streamUrl = u,
             subtitleUrl = gf.subtitleUrl,
             referer = "https://www.gapfilm.ir/",
             isGeoBlocked = false,
           )
         }
       }
       return@withContext null
     }

     val m = Regex("""/player/(\d+)""", RegexOption.IGNORE_CASE).find(cleanUrl) ?: return@withContext null
     val postId = m.groupValues[1]
     val uri = runCatching { Uri.parse(cleanUrl) }.getOrNull()
     val season = uri?.getQueryParameter("season")?.toIntOrNull() ?: 0
     val episode = uri?.getQueryParameter("episode")?.toIntOrNull() ?: 0
     val initialVariant = uri?.getQueryParameter("variant")?.trim()?.lowercase()
       ?.takeIf { it in setOf("sub", "dub", "original", "auto") } ?: "auto"
     val releaseId = uri?.getQueryParameter("release_id")?.trim().orEmpty()
     val ref = pageUrl.ifBlank { "https://hexdl.com/" }

     // Optional guest nonce (empty for guests — never send blank X-WP-Nonce!)
     val nonce = runCatching {
       val nReq = Request.Builder()
         .url("https://hexdl.com/wp-admin/admin-ajax.php?action=hexpro_cinema_rest_nonce")
         .header("User-Agent", CHROME_UA)
         .header("Accept", "application/json")
         .header("Referer", ref)
         .build()
       client.newCall(nReq).execute().use { r ->
         val body = r.body?.string().orEmpty()
         runCatching {
           val j = JSONObject(body)
           j.optString("nonce").ifBlank { j.optJSONObject("data")?.optString("nonce").orEmpty() }
             .takeIf { it.isNotBlank() && !it.equals("null", true) }.orEmpty()
         }.getOrDefault("")
       }
     }.getOrDefault("")

     suspend fun parsePlaybackJson(code: Int, body: String): ResolvedHexdlPlayback? {
       if (body.isBlank()) return null
       if (code == 403 && (body.contains("فیلترشکن") || body.contains("outside_iran", true))) {
         return ResolvedHexdlPlayback(streamUrl = "", isGeoBlocked = true)
       }
       val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
       if (json.optString("code").equals("outside_iran", true)) {
         return ResolvedHexdlPlayback(streamUrl = "", isGeoBlocked = true)
       }
       val dataRoot = json.optJSONObject("data") ?: json
       if (dataRoot.optBoolean("ok", true) == false && dataRoot.optJSONObject("player") == null) return null
       val playerObj = dataRoot.optJSONObject("player") ?: json.optJSONObject("player") ?: return null

       val sourcePage = playerObj.optString("source_page").trim()
       val playerSubVtt = playerObj.optString("subtitle_vtt").trim()
         .takeIf { it.startsWith("http", true) }.orEmpty()

       data class Cand(val height: Int, val url: String, val isHls: Boolean, val subVtt: String)
       val directCands = mutableListOf<Cand>()
       val gapfilmCands = mutableListOf<String>()

       fun collectObj(obj: JSONObject?) {
         if (obj == null) return
         val rawU = AnimeSiteHelpers.decodeHtmlEntitiesInUrl(obj.optString("url").trim())
         if (!rawU.startsWith("http", true) || rawU.equals("null", true)) return
         val protocol = obj.optString("protocol").trim().lowercase()
         val action = obj.optString("action").trim().lowercase()
         if (AnimeSiteHelpers.isHexdlGapfilmRedirectUrl(rawU)) {
           gapfilmCands.add(rawU)
           return
         }
         if (protocol == "external" || action == "browser_open") return
         val fixedU = appendUperaRefIfNeeded(rawU, sourcePage)
         val isHls = protocol == "hls" || fixedU.contains(".m3u8", true)
         val sVtt = obj.optString("subtitle_vtt").trim().takeIf { it.startsWith("http", true) }.orEmpty()
         directCands.add(Cand(obj.optInt("height", 0), fixedU, isHls, sVtt))
       }

       collectObj(playerObj.optJSONObject("primary"))
       val sources = playerObj.optJSONArray("sources")
       if (sources != null) for (i in 0 until sources.length()) collectObj(sources.optJSONObject(i))
       val fallbacks = playerObj.optJSONArray("fallback_sources")
       if (fallbacks != null) for (i in 0 until fallbacks.length()) collectObj(fallbacks.optJSONObject(i))

       // Also check direct `player.url` (used by HexDL single-source responses!)
       val directTopUrl = AnimeSiteHelpers.decodeHtmlEntitiesInUrl(playerObj.optString("url").trim())
       if (directTopUrl.startsWith("http", true) && !directTopUrl.equals("null", true)) {
         if (AnimeSiteHelpers.isHexdlGapfilmRedirectUrl(directTopUrl)) {
           gapfilmCands.add(directTopUrl)
         } else {
           val fixedTop = appendUperaRefIfNeeded(directTopUrl, sourcePage)
           directCands.add(Cand(0, fixedTop, fixedTop.contains(".m3u8", true), playerSubVtt))
         }
       }

       val bestDirect = directCands.firstOrNull { it.isHls }
         ?: directCands.sortedByDescending { it.height }.firstOrNull()

       if (bestDirect != null) {
         var sub = bestDirect.subVtt.ifBlank { playerSubVtt }
         if (sub.isBlank()) {
           val tracks = playerObj.optJSONArray("subtitles") ?: playerObj.optJSONArray("tracks")
           if (tracks != null) {
             for (i in 0 until tracks.length()) {
               val t = tracks.optJSONObject(i) ?: continue
               val u = t.optString("url").ifBlank { t.optString("src") }.trim()
               if (u.startsWith("http", true)) { sub = u; break }
             }
           }
         }
         return ResolvedHexdlPlayback(
           streamUrl = bestDirect.url,
           subtitleUrl = sub,
           referer = ref,
           isGeoBlocked = false,
         )
       }

       // If playback only returned a GapFilm redirect URL, resolve it cleanly via GapfilmMediaResolver!
       for (gfUrl in gapfilmCands.distinct()) {
         val gf = com.example.data.media.GapfilmMediaResolver.resolve(gfUrl)
         if (gf != null) {
           if (gf.isVpnBlocked) return ResolvedHexdlPlayback(streamUrl = "", isGeoBlocked = true)
           val u = gf.streamUrl.ifBlank { gf.downloadUrl }
           if (u.isNotBlank()) {
             return ResolvedHexdlPlayback(
               streamUrl = u,
               subtitleUrl = gf.subtitleUrl.ifBlank { playerSubVtt },
               referer = "https://www.gapfilm.ir/",
               isGeoBlocked = false,
             )
           }
         }
       }
       return null
     }

     fun postPlayback(variantToTry: String, withVlcHeader: Boolean): Pair<Int, String> {
       val payload = JSONObject().apply {
         put("season", season)
         put("episode", episode)
         put("variant", variantToTry)
         put("release_id", releaseId)
       }.toString()
       val rb = Request.Builder()
         .url("https://hexdl.com/wp-json/hexpro/v1/cinema-player/v1/$postId/playback")
         .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
         .header("User-Agent", CHROME_UA)
         .header("Accept", "application/json")
         .header("Accept-Language", "fa-IR,fa;q=0.9,en-US;q=0.8")
         .header("Referer", ref)
         .header("Origin", "https://hexdl.com")
         .header("Cache-Control", "no-store")
       if (withVlcHeader) rb.header("X-HexDL-iOS-VLC", "1")
       if (nonce.isNotBlank()) rb.header("X-WP-Nonce", nonce)
       return runCatching {
         client.newCall(rb.build()).execute().use { r -> r.code to r.body?.string().orEmpty() }
       }.getOrDefault(-1 to "")
     }

     fun getPlayback(variantToTry: String): Pair<Int, String> {
       val rb = Request.Builder()
         .url("https://hexdl.com/wp-json/hexpro/v1/cinema-player/v1/titles/$postId/playback/$season/$episode/$variantToTry")
         .header("User-Agent", CHROME_UA)
         .header("Accept", "application/json")
         .header("Accept-Language", "fa-IR,fa;q=0.9,en-US;q=0.8")
         .header("Referer", ref)
       if (nonce.isNotBlank()) rb.header("X-WP-Nonce", nonce)
       return runCatching {
         client.newCall(rb.build()).execute().use { r -> r.code to r.body?.string().orEmpty() }
       }.getOrDefault(-1 to "")
     }

     // Try sequence: POST web -> POST VLC -> POST auto -> GET titles/playback
     val attempts = buildList {
       add { postPlayback(initialVariant, withVlcHeader = false) }
       add { postPlayback(initialVariant, withVlcHeader = true) }
       if (initialVariant != "auto") {
         add { postPlayback("auto", withVlcHeader = false) }
       }
       add { getPlayback(initialVariant) }
       if (initialVariant != "auto") {
         add { getPlayback("auto") }
       }
     }
     for (call in attempts) {
       val (code, body) = call()
       val parsed = parsePlaybackJson(code, body)
       if (parsed != null) return@withContext parsed
     }
     null
   }
   ```

---

### فایل ۶: `app/src/main/java/com/example/data/media/CardinalDownloadManager.kt`

1. **حل پیش‌از-دانلود برای لینک‌های `h3x.ir/g/[sd]/...` و `gapfilm.ir/download/...` (حدود خط `376`, قبل از شروع حلقه `while (attempt < maxAttempts)`):**
   ```kotlin
   if (category == DownloadCategory.VIDEO && GapfilmMediaResolver.isGapfilmOrH3xRedirect(currentUrl)) {
     val gf = GapfilmMediaResolver.resolve(currentUrl)
     if (gf?.isVpnBlocked == true) {
       val fail = DownloadState.Failed(gf.errorMessage)
       _activeTasksFlow.update { it + (resolvedUrl to fail) }
       return@withContext fail
     }
     val direct = gf?.downloadUrl?.takeIf { it.startsWith("http", true) }
     if (!direct.isNullOrBlank()) {
       currentUrl = direct
       currentReferer = null // Direct GapFilm/CDN file links work cleanly without cross-site Referer
     }
   }
   ```
2. **حذف هدر `Origin` از درخواست GET دانلود و افزودن `Accept-Language` (خطوط `396–405`):**
   ```kotlin
   .header("Accept", "*/*")
   .header("Accept-Language", "fa-IR,fa;q=0.9,en-US;q=0.8,en;q=0.7")
   .header("Accept-Encoding", "identity")
   if (!currentReferer.isNullOrBlank()) {
     reqBuilder.header("Referer", currentReferer!!)
     // NEVER attach Origin header on plain GET file downloads — CDNs like Boxra/hxdl.ir reject cross-origin GETs!
   }
   ```
3. **مدیریت کامل `403` (هم با `Referer` و هم بدون `Referer` + تشخیص پیام VPN باکسرا!) در خطوط `448–454`:**
   ```kotlin
   if (code == 403) {
     val errSnippet = runCatching { res.body?.string()?.take(2048).orEmpty() }.getOrDefault("")
     if (errSnippet.contains("VPN", ignoreCase = true) ||
       errSnippet.contains("فیلترشکن") ||
       errSnippet.contains("باکسرا")
     ) {
       lastErrorMsg = "سرور دانلود HexDL با فیلترشکن کار نمی‌کند؛ لطفاً VPN خود را خاموش کنید و دوباره تلاش کنید."
       return@use
     }
     if (attempt < maxAttempts) {
       if (!currentReferer.isNullOrBlank() && !triedHtmlRefererToggle) {
         // Most direct Iranian download servers (hxdl.ir / h3x.ir / CDN) accept direct requests WITHOUT Referer
         triedHtmlRefererToggle = true
         currentReferer = null
         disableRangeForThisDownload = true
         runCatching { partFile.delete() }
         shouldRetry = true
         return@use
       }
       if (currentReferer.isNullOrBlank() && !triedSelfReferer) {
         triedSelfReferer = true
         currentReferer = HtmlVideoUrlResolver.originForUrl(res.request.url.toString())
         disableRangeForThisDownload = true
         shouldRetry = !currentReferer.isNullOrBlank()
         if (shouldRetry) return@use
       }
     }
   }
   ```
4. **تشخیص ریدایرکت به صفحه Next.js گپ‌فیلم داخل `tryFollowHtmlWrapper` (خط `489`):**
   - بعد از خواندن `html` و `finalReqUrl`:
     - اول چک کنید اگر `html` پیام VPN/فیلترشکن (`"فیلترشکن"` یا `"VPN خود را قطع کنید"` یا `"باکسرا"`) دارد، `lastErrorMsg = "فیلترشکن شما روشن است؛ برای دانلود از HexDL لطفاً VPN را خاموش کنید."` و بلافاصله `return false`.
     - دوم چک کنید اگر `GapfilmMediaResolver.isGapfilmOrH3xRedirect(finalReqUrl)` یا `html.contains("گپ فیلم")` با `__NEXT_DATA__` بود:
       - `val gf = runBlocking { GapfilmMediaResolver.resolve(finalReqUrl, htmlHint = html) }` (یا `tryFollowHtmlWrapper` را `suspend` کنید که خیلی تمیزتر است!).
       - اگر `gf?.isVpnBlocked == true`: پیام VPN و `return false`.
       - اگر `gf?.downloadUrl?.startsWith("http", true) == true`:
         `currentUrl = gf.downloadUrl; currentReferer = null; htmlHops++; disableRangeForThisDownload = true; runCatching { partFile.delete() }; followedHtmlHop = true; return true`.

---

### فایل ۷: `app/src/main/java/com/example/ui/viewmodel/AnimeHubViewModel.kt` (`openNativePlayer`, خطوط `982–1125`)

1. **پشتیبانی از پخش لینک‌های `h3x.ir/g/[sd]/` و `gapfilm.ir` و پاک کردن fallback خراب در `openNativePlayer`:**
   - در شاخه `hexdl_external` (خط `989`): در `sameEpFallback` لینک‌های ریدایرکت گپ‌فیلم را اولویت آخر بگذارید:
     - اول دنبال لینک مستقیم واقعی (`!AnimeSiteHelpers.isHexdlGapfilmRedirectUrl(it.url)`) بگردید.
     - در پایان شاخه `hexdl_external`: اگر `resolved?.streamUrl` خالی بود و `sameEpFallback` پیدا شد، اگر `sameEpFallback` خودش `isHexdlGapfilmRedirectUrl` بود آن را اول با `GapfilmMediaResolver.resolve` تبدیل کنید؛ و اگر هیچ منبع مستقیم ExoPlayer پیدا نشد آنگاه `activeWebViewStream = stream` باز شود.
   - **بسیار مهم — دقیقاً قبل از انتهای `openNativePlayer` (خط `1105`, وقتی `stream.playerType == "video"` از روی دکمه پخش یک ردیف دانلود کلیک شده!):**
     ```kotlin
     if (com.example.data.media.GapfilmMediaResolver.isGapfilmOrH3xRedirect(stream.url)) {
       viewModelScope.launch {
         _uiState.update { it.copy(isResolvingStream = true) }
         val gf = com.example.data.media.GapfilmMediaResolver.resolve(stream.url)
         val directPlay = gf?.streamUrl?.ifBlank { gf.downloadUrl }.orEmpty()
         when {
           gf?.isVpnBlocked == true -> {
             _uiState.update {
               it.copy(
                 isResolvingStream = false,
                 statusMessage = "فیلترشکن شما روشن است؛ برای پخش آنلاین از HexDL لطفاً VPN را خاموش کنید.",
               )
             }
           }
           directPlay.isNotBlank() -> {
             _uiState.update {
               it.copy(
                 isResolvingStream = false,
                 activePlayerStream = stream.copy(
                   url = directPlay,
                   subtitleUrl = gf?.subtitleUrl.orEmpty().ifBlank { stream.subtitleUrl },
                   playerType = "video",
                 ),
                 activePlayerGuestKeys = emptyMap(),
                 activePlayerAccess = "full",
                 activePlayerWatchUrl = "https://www.gapfilm.ir/",
               )
             }
           }
           else -> {
             _uiState.update {
               it.copy(
                 isResolvingStream = false,
                 activeWebViewStream = stream,
               )
             }
           }
         }
       }
       return
     }

     val fallbackWatchReferer = _uiState.value.selectedDetail?.url?.ifBlank { _uiState.value.detailUrl }.orEmpty()
     _uiState.update {
       it.copy(
         activePlayerStream = stream,
         activePlayerGuestKeys = emptyMap(),
         activePlayerAccess = "full",
         activePlayerWatchUrl = fallbackWatchReferer,
       )
     }
     ```
     (توجه: قرار دادن `fallbackWatchReferer` به جای `""` باعث می‌شود وقتی کاربر روی دکمه پخش کنار هر لینک دانلود مستقیم HexDL (`h3x.ir/s7/...` یا `hub.hxdl.ir/...`) می‌زند، ExoPlayer هدر `Referer` صحیح داشته باشد و در صورت `403` یک بار بدون `Referer` retry بزند!)

---

### فایل ۸: `app/src/main/java/com/example/ui/screens/AnimeDetailOverlay.kt`

1. **در `firstPlayableStream` (خط `199`) و `quickPlayStream` (خط `1106`):**
   - هنگام انتخاب `directDlStream` برای `hexdl`، لینک‌های مستقیم واقعی (`!AnimeSiteHelpers.isHexdlGapfilmRedirectUrl(it.url)`) را بر لینک‌های گپ‌فیلم اولویت دهید، و اگر برای آن قسمت فقط لینک `/player/{postId}/` رسمی یا لینک مستقیم واقعی بود به ترتیب:
     `directNonGapfilmDl ?: hexdlPlayerStream ?: anyDirectDl`
2. **در `onStartDownload` (خط `987`):**
   - پسوند فایل را با `AnimeSiteHelpers.safeVideoFileExtension(dl.url, fallback = "mp4")` محاسبه کنید تا فایل‌هایی با URL بدون پسوند (یا `/dl/12345`) هرگز پسوند اشتباه `.ir`/`.com` نگیرند!
   - همچنین برای HexDL `downloadReferer` را فقط ریشه `"https://hexdl.com/"` (نه URL بلند با اسلاگ) بگذارید تا با قوانین hotlink سرورها تداخل نداشته باشد.

---

### فایل ۹: `app/src/main/java/com/example/ui/screens/AnimeVideoPlayerDialog.kt`

1. **اصلاح `User-Agent` استاندارد Chrome Mobile (خط `211`):**
   - رشته `"Cardinal/4.8"` را حذف کنید و از Chrome Mobile UA استاندارد استفاده کنید:
     `"Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"`
2. **تشخیص درست نوع زیرنویس `.srt` در کنار `.vtt` (خط `247`):**
   ```kotlin
   val subMime = if (subtitleUrl.substringBefore('?').endsWith(".srt", ignoreCase = true)) {
     MimeTypes.APPLICATION_SUBRIP
   } else {
     MimeTypes.TEXT_VTT
   }
   ```
3. **تقویت retry خودکار بدون Referer (خط `276`):**
   - اگر `refererUrl` پر بود و ExoPlayer خطای `IO_BAD_HTTP_STATUS`، `IO_NETWORK_CONNECTION_FAILED`، `IO_UNSPECIFIED` یا `PARSING_CONTAINER_UNSUPPORTED` داد، یک بار بدون `Referer` (`stripRefererOnRetry = true`) ری‌ترای بزند!

---

### فایل ۱۰: `app/src/main/java/com/example/ui/components/CardinalMediaWebViewDialog.kt` و `AnimeHomeScreen.kt`

1. **در `CardinalMediaWebViewDialog.kt` (خط `133` و `314`):**
   - پارامتر اختیاری جدید اضافه کنید:
     ```kotlin
     refererUrl: String = "",
     onDownloadIntercepted: ((downloadUrl: String, suggestedName: String?, mimeType: String?) -> Unit)? = null,
     ```
   - در `loadUrl`: اگر `refererUrl.startsWith("http", true)` بود، `"Referer" to refererUrl` را به هدرهای `loadUrl` اضافه کنید.
   - در `setDownloadListener`:
     ```kotlin
     setDownloadListener { downloadUrl, _, contentDisposition, mimeType, _ ->
       val cleanDl = downloadUrl?.trim().orEmpty()
       if (cleanDl.startsWith("http", true) && onDownloadIntercepted != null) {
         val guessed = runCatching {
           android.webkit.URLUtil.guessFileName(cleanDl, contentDisposition, mimeType)
         }.getOrNull()
         onDownloadIntercepted(cleanDl, guessed, mimeType)
       } else {
         onStartDownload?.invoke()
       }
     }
     ```
2. **در `AnimeHomeScreen.kt` (خط `470`):**
   - به `CardinalMediaWebViewDialog` هم `refererUrl` صفحه جزئیات و هم `onDownloadIntercepted` را پاس دهید تا اگر هر صفحه‌ای (از جمله صفحه دانلود گپ‌فیلم یا HexDL در حالت fallback وب‌ویو) شروع به دانلود کرد، مستقیماً به `downloadManager.download(...)` در خود اپلیکیشن ارسال شود و toast «دانلود آغاز شد» نشان دهد!

---

## چک‌لیست تست واحد و بیلد (الزامی)

یک فایل تست واحد (`HexdlV483Test.kt` یا تکمیل `AnimeHubV482Test.kt`) اضافه و اجرا کنید که تمام موارد زیر را تأیید کند:
1. **`GapfilmMediaResolver.parseSpecFromUrlOrHtml`:**
   - ورودی `https://h3x.ir/g/d/23587/3/23/4.mp4` -> `contentId=23587, season=3, episode=23, quality=4, format="mp4"`.
   - ورودی `https://www.gapfilm.ir/download/HEXDL/23587?season=3&episode=23&format=mp4&quality=4` -> دقیقاً همان spec.
   - ورودی HTML دارای `<script id="__NEXT_DATA__">` گپ‌فیلم -> دقیقاً همان spec.
2. **بازگشایی JSON `account-api/v1/access`:**
   - تست پارس پاسخ `{"success":true,"data":{"allowed":true,"download_html":"<a href=\"https://h3x.ir/s7/series/Test.S01E01.720p.mkv\">دانلود 720p (280 مگابایت)</a>"}}` -> `allowed == true` و `parseHexdlDetail` آن را به عنوان `AnimeDownloadLink` با `size = "280 MB"` و `quality = "720p"` استخراج کند.
3. **`parseHexdlDetail` روی صفحه انیمه سینمایی دارای `#hex-cinema-web-player-config` (`movieChoices`) و `[data-hex-cinema-player]`:**
   - ساخت خودکار استریم `https://hexdl.com/player/140801/?season=0&episode=0&variant=sub` با `playerType = "hexdl_external"`.
4. **`AnimeSiteHelpers.safeVideoFileExtension`:**
   - برای `https://h3x.ir/dl/12345` خروجی `"mp4"` (نه `"ir"`!)؛ برای `https://h3x.ir/s7/test.mkv?token=1` خروجی `"mkv"`.
5. **اجرای کامل بیلد و تست بدون خطا:**
   ```bash
   ./gradlew testDebugUnitTest assembleDebug
   ```
