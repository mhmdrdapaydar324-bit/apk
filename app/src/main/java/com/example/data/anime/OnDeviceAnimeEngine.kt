package com.example.data.anime

import android.content.Context
import android.net.Uri
import android.util.LruCache
import com.example.data.model.AnimeCardItem
import com.example.data.model.AnimeDetailResult
import com.example.data.model.AnimeDownloadLink
import com.example.data.model.AnimeListResult
import com.example.data.model.AnimeSiteDto
import com.example.data.model.AnimeStreamLink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class ResolvedNinjaStream(
  val m3u8Url: String,
  val subtitleUrl: String = "",
  val directMp4Url: String = "",
  val keyProtected: Boolean = false,
  val playbackAccess: String = "full", // "full" | "preview" | "locked"
  val guestKeyBytes: Map<Int, ByteArray> = emptyMap(),
)

data class ResolvedHexdlPlayback(
  val streamUrl: String,
  val subtitleUrl: String = "",
  val referer: String = "https://hexdl.com/",
  val isGeoBlocked: Boolean = false,
)

/**
 * 100% On-Device Anime Extraction Engine with 2-Tier Cache (RAM + Disk) & In-Flight Coalescing.
 * NEVER touches best-zone.ir — all requests go directly from the user's phone IP
 * with zero Cardinal Authorization header, Chrome UA, and Iranian Accept-Language.
 */
object OnDeviceAnimeEngine {

  private const val LIST_CACHE_TTL_MS = 20L * 60L * 1000L
  private const val DETAIL_CACHE_TTL_MS = 60L * 60L * 1000L
  private const val DISK_CACHE_DIR_NAME = "cardinal_anime_cache_v483"
  private const val DISK_CACHE_MAX_FILES = 60
  private const val DISK_CACHE_MAX_BYTES = 250 * 1024
  private const val CHROME_UA =
    "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

  private class HttpStatusException(val code: Int, message: String) : IllegalStateException(message)

  private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val sessionCookies = ConcurrentHashMap<String, List<Cookie>>()
  private val sessionCookieJar = object : CookieJar {
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
      if (cookies.isEmpty()) return
      val now = System.currentTimeMillis()
      val existing = sessionCookies[url.host].orEmpty()
        .filter { it.expiresAt >= now }
        .associateBy { it.name }
        .toMutableMap()
      cookies.forEach { cookie ->
        if (cookie.expiresAt >= now) existing[cookie.name] = cookie else existing.remove(cookie.name)
      }
      if (existing.isEmpty()) {
        sessionCookies.remove(url.host)
      } else {
        if (sessionCookies.size >= 64 && !sessionCookies.containsKey(url.host)) {
          val iter = sessionCookies.entries.iterator()
          while (iter.hasNext()) {
            val entry = iter.next()
            if (entry.value.none { it.expiresAt >= now }) iter.remove()
          }
          if (sessionCookies.size >= 64) {
            sessionCookies.keys.firstOrNull()?.let { sessionCookies.remove(it) }
          }
        }
        sessionCookies[url.host] = existing.values.toList()
      }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
      val list = sessionCookies[url.host] ?: return emptyList()
      val now = System.currentTimeMillis()
      val valid = list.filter { it.expiresAt >= now }
      if (valid.isEmpty()) {
        sessionCookies.remove(url.host)
      } else if (valid.size != list.size) {
        sessionCookies[url.host] = valid
      }
      return valid
    }
  }

  private val client: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .cookieJar(sessionCookieJar)
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(15, TimeUnit.SECONDS)
      .writeTimeout(15, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .build()
  }

  private val listCache = LruCache<String, Pair<Long, AnimeListResult>>(40)
  private val detailCache = LruCache<String, Pair<Long, AnimeDetailResult>>(35)
  private val inFlightLists = ConcurrentHashMap<String, Deferred<AnimeListResult>>()
  private val inFlightDetails = ConcurrentHashMap<String, Deferred<Result<AnimeDetailResult>>>()
  private val diskLock = Any()

  @Volatile
  private var diskCacheDir: File? = null

  fun init(context: Context) {
    initDiskCacheDir(File(context.applicationContext.cacheDir, DISK_CACHE_DIR_NAME))
  }

  internal fun initDiskCacheDir(dir: File) {
    synchronized(diskLock) {
      if (!dir.exists()) {
        runCatching { dir.mkdirs() }
      }
      diskCacheDir = dir
    }
  }

  fun trimMemoryCaches(aggressive: Boolean) {
    if (aggressive) {
      listCache.evictAll()
      detailCache.evictAll()
    } else {
      listCache.trimToSize(10)
      detailCache.trimToSize(10)
    }
  }

  private fun sha256Hex(key: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
    val sb = StringBuilder(digest.size * 2)
    for (b in digest) {
      val v = b.toInt() and 0xFF
      sb.append("0123456789abcdef"[v ushr 4])
      sb.append("0123456789abcdef"[v and 0x0F])
    }
    return sb.toString()
  }

  private fun diskFileFor(key: String): File? {
    val dir = diskCacheDir ?: return null
    return File(dir, "${sha256Hex(key)}.json")
  }

  private fun enforceDiskCacheLimitLocked(dir: File) {
    val files = dir.listFiles()?.filter { it.isFile } ?: return
    if (files.size <= DISK_CACHE_MAX_FILES) return
    val toDelete = files.sortedBy { it.lastModified() }.take(files.size - DISK_CACHE_MAX_FILES)
    toDelete.forEach { runCatching { it.delete() } }
  }

  private fun writeDiskEnvelope(key: String, data: JSONObject) {
    val dir = diskCacheDir ?: return
    val payload = JSONObject()
      .put("ts", System.currentTimeMillis())
      .put("data", data)
      .toString()
    val bytes = payload.toByteArray(Charsets.UTF_8)
    if (bytes.size > DISK_CACHE_MAX_BYTES) return
    synchronized(diskLock) {
      runCatching {
        if (!dir.exists()) dir.mkdirs()
        val f = File(dir, "${sha256Hex(key)}.json")
        f.writeBytes(bytes)
        enforceDiskCacheLimitLocked(dir)
      }
    }
  }

  private fun readDiskEnvelope(key: String, ttlMs: Long): JSONObject? {
    val f = diskFileFor(key) ?: return null
    if (!f.exists() || !f.isFile) return null
    return runCatching {
      val obj = JSONObject(f.readText(Charsets.UTF_8))
      val ts = obj.optLong("ts", 0L)
      if (ts <= 0L || System.currentTimeMillis() - ts >= ttlMs) {
        runCatching { f.delete() }
        return null
      }
      obj.optJSONObject("data")
    }.getOrNull()
  }

  internal fun serializeListResult(result: AnimeListResult): JSONObject {
    val arr = JSONArray()
    for (item in result.items) {
      arr.put(
        JSONObject()
          .put("siteKey", item.siteKey)
          .put("siteName", item.siteName)
          .put("title", item.title)
          .put("url", item.url)
          .put("poster", item.poster)
          .put("year", item.year)
          .put("rating", item.rating)
          .put("badge", item.badge)
          .put("meta", item.meta)
          .put("genres", JSONArray(item.genres))
          .put("isBookmarked", item.isBookmarked)
      )
    }
    return JSONObject()
      .put("page", result.page)
      .put("hasNext", result.hasNext)
      .put("items", arr)
  }

  internal fun deserializeListResult(obj: JSONObject): AnimeListResult {
    val items = mutableListOf<AnimeCardItem>()
    val arr = obj.optJSONArray("items")
    if (arr != null) {
      for (i in 0 until arr.length()) {
        val it = arr.optJSONObject(i) ?: continue
        val gArr = it.optJSONArray("genres")
        val genres = mutableListOf<String>()
        if (gArr != null) {
          for (j in 0 until gArr.length()) {
            val g = gArr.optString(j)
            if (g.isNotBlank()) genres.add(g)
          }
        }
        items.add(
          AnimeCardItem(
            siteKey = it.optString("siteKey"),
            siteName = it.optString("siteName"),
            title = it.optString("title"),
            url = it.optString("url"),
            poster = it.optString("poster"),
            year = it.optString("year"),
            rating = it.optString("rating"),
            badge = it.optString("badge"),
            meta = it.optString("meta"),
            genres = genres,
            isBookmarked = it.optBoolean("isBookmarked", false),
          )
        )
      }
    }
    return AnimeListResult(
      items = items,
      page = obj.optInt("page", 1),
      hasNext = obj.optBoolean("hasNext", false),
    )
  }

  internal fun serializeDetailResult(detail: AnimeDetailResult): JSONObject {
    val dlArr = JSONArray()
    for (dl in detail.downloads) {
      dlArr.put(
        JSONObject()
          .put("label", dl.label)
          .put("quality", dl.quality)
          .put("size", dl.size)
          .put("subType", dl.subType)
          .put("season", dl.season)
          .put("seasonLabel", dl.seasonLabel)
          .put("episode", dl.episode)
          .put("episodeLabel", dl.episodeLabel)
          .put("url", dl.url)
          .put("isDir", dl.isDir)
      )
    }
    val stArr = JSONArray()
    for (st in detail.streams) {
      stArr.put(
        JSONObject()
          .put("label", st.label)
          .put("quality", st.quality)
          .put("season", st.season)
          .put("seasonLabel", st.seasonLabel)
          .put("episode", st.episode)
          .put("episodeLabel", st.episodeLabel)
          .put("thumbnail", st.thumbnail)
          .put("url", st.url)
          .put("playerType", st.playerType)
          .put("isVip", st.isVip)
          .put("subtitleUrl", st.subtitleUrl)
      )
    }
    val grpArr = JSONArray()
    for ((lbl, u) in detail.episodeGroups) {
      grpArr.put(JSONObject().put("label", lbl).put("url", u))
    }
    return JSONObject()
      .put("siteKey", detail.siteKey)
      .put("siteName", detail.siteName)
      .put("url", detail.url)
      .put("title", detail.title)
      .put("poster", detail.poster)
      .put("description", detail.description)
      .put("year", detail.year)
      .put("rating", detail.rating)
      .put("genres", JSONArray(detail.genres))
      .put("downloads", dlArr)
      .put("streams", stArr)
      .put("episodeGroups", grpArr)
      .put("notice", detail.notice)
      .put("isBookmarked", detail.isBookmarked)
  }

  internal fun deserializeDetailResult(obj: JSONObject): AnimeDetailResult {
    val genres = mutableListOf<String>()
    obj.optJSONArray("genres")?.let { gArr ->
      for (i in 0 until gArr.length()) {
        val g = gArr.optString(i)
        if (g.isNotBlank()) genres.add(g)
      }
    }
    val downloads = mutableListOf<AnimeDownloadLink>()
    obj.optJSONArray("downloads")?.let { dArr ->
      for (i in 0 until dArr.length()) {
        val d = dArr.optJSONObject(i) ?: continue
        downloads.add(
          AnimeDownloadLink(
            label = d.optString("label"),
            quality = d.optString("quality"),
            size = d.optString("size"),
            subType = d.optString("subType"),
            season = d.optInt("season", 1),
            seasonLabel = d.optString("seasonLabel", "فصل ۱"),
            episode = d.optInt("episode", 0),
            episodeLabel = d.optString("episodeLabel", "نسخه کامل"),
            url = d.optString("url"),
            isDir = d.optBoolean("isDir", false),
          )
        )
      }
    }
    val streams = mutableListOf<AnimeStreamLink>()
    obj.optJSONArray("streams")?.let { sArr ->
      for (i in 0 until sArr.length()) {
        val s = sArr.optJSONObject(i) ?: continue
        streams.add(
          AnimeStreamLink(
            label = s.optString("label"),
            quality = s.optString("quality"),
            season = s.optInt("season", 1),
            seasonLabel = s.optString("seasonLabel", "فصل ۱"),
            episode = s.optInt("episode", 0),
            episodeLabel = s.optString("episodeLabel", "نسخه کامل"),
            thumbnail = s.optString("thumbnail"),
            url = s.optString("url"),
            playerType = s.optString("playerType", "web"),
            isVip = s.optBoolean("isVip", false),
            subtitleUrl = s.optString("subtitleUrl"),
          )
        )
      }
    }
    val groups = mutableListOf<Pair<String, String>>()
    obj.optJSONArray("episodeGroups")?.let { gArr ->
      for (i in 0 until gArr.length()) {
        val g = gArr.optJSONObject(i) ?: continue
        val l = g.optString("label")
        val u = g.optString("url")
        if (u.isNotBlank()) groups.add(l to u)
      }
    }
    return AnimeDetailResult(
      siteKey = obj.optString("siteKey"),
      siteName = obj.optString("siteName"),
      url = obj.optString("url"),
      title = obj.optString("title"),
      poster = obj.optString("poster"),
      description = obj.optString("description"),
      year = obj.optString("year"),
      rating = obj.optString("rating"),
      genres = genres,
      downloads = downloads,
      streams = streams,
      seasons = AnimeSiteHelpers.buildSeasonBuckets(downloads, streams),
      episodeGroups = groups,
      notice = obj.optString("notice"),
      isBookmarked = obj.optBoolean("isBookmarked", false),
    )
  }

  internal fun writeListCacheForTesting(cacheKey: String, result: AnimeListResult) {
    if (result.error != null || result.items.isEmpty()) return
    listCache.put(cacheKey, System.currentTimeMillis() to result)
    writeDiskEnvelope("list|$cacheKey", serializeListResult(result))
  }

  internal fun readListCache(cacheKey: String): AnimeListResult? {
    listCache.get(cacheKey)?.let { (ts, cached) ->
      if (System.currentTimeMillis() - ts < LIST_CACHE_TTL_MS) return cached
    }
    val diskObj = readDiskEnvelope("list|$cacheKey", LIST_CACHE_TTL_MS) ?: return null
    val parsed = runCatching { deserializeListResult(diskObj) }.getOrNull() ?: return null
    if (parsed.items.isEmpty()) return null
    listCache.put(cacheKey, System.currentTimeMillis() to parsed)
    return parsed
  }

  internal fun writeDetailCacheForTesting(url: String, detail: AnimeDetailResult) {
    if (OnDeviceAnimeParsers.isBotChallengeNotice(detail.notice)) return
    detailCache.put(url, System.currentTimeMillis() to detail)
    writeDiskEnvelope("detail|$url", serializeDetailResult(detail))
  }

  internal fun readDetailCache(url: String): AnimeDetailResult? {
    detailCache.get(url)?.let { (ts, cached) ->
      if (System.currentTimeMillis() - ts < DETAIL_CACHE_TTL_MS) return cached
    }
    val diskObj = readDiskEnvelope("detail|$url", DETAIL_CACHE_TTL_MS) ?: return null
    val parsed = runCatching { deserializeDetailResult(diskObj) }.getOrNull() ?: return null
    if (OnDeviceAnimeParsers.isBotChallengeNotice(parsed.notice)) return null
    detailCache.put(url, System.currentTimeMillis() to parsed)
    return parsed
  }

  private fun fetchHtml(
    url: String,
    referer: String? = null,
    accept: String = "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
    origin: String? = null,
  ): Result<String> = runCatching {
    val req = Request.Builder()
      .url(url)
      .header("User-Agent", CHROME_UA)
      .header("Accept", accept)
      .header("Accept-Language", "fa-IR,fa;q=0.9,en;q=0.8")
      .apply {
        if (!referer.isNullOrBlank()) header("Referer", referer)
        if (!origin.isNullOrBlank()) header("Origin", origin)
      }
      .get()
      .build()

    client.newCall(req).execute().use { resp ->
      if (!resp.isSuccessful) {
        throw HttpStatusException(resp.code, "خطای سرور سایت (کد ${resp.code})")
      }
      resp.body?.string().orEmpty()
    }
  }

  private fun fetchBytes(
    url: String,
    referer: String? = null,
    origin: String? = null,
  ): ByteArray? = runCatching {
    val req = Request.Builder()
      .url(url)
      .header("User-Agent", CHROME_UA)
      .header("Accept", "*/*")
      .apply {
        if (!referer.isNullOrBlank()) header("Referer", referer)
        if (!origin.isNullOrBlank()) header("Origin", origin)
      }
      .get()
      .build()

    client.newCall(req).execute().use { resp ->
      if (!resp.isSuccessful) return@runCatching null
      resp.body?.bytes()
    }
  }.getOrNull()

  suspend fun fetchList(
    site: AnimeSiteDto,
    page: Int = 1,
    genreKey: String = "all",
    forceRefresh: Boolean = false,
  ): AnimeListResult = withContext(Dispatchers.IO) {
    val cacheKey = "${site.siteKey}|$genreKey|$page"
    if (!forceRefresh) {
      readListCache(cacheKey)?.let { return@withContext it }
    }
    val existing = inFlightLists[cacheKey]
    if (existing != null && !forceRefresh) {
      return@withContext existing.await()
    }
    val deferred = engineScope.async {
      try {
        val targetUrl = AnimeSiteHelpers.buildListUrl(site, page, genreKey)
        val referer = site.baseUrl.trimEnd('/') + "/"
        var htmlRes = fetchHtml(targetUrl, referer = referer)

        // ZardFilm HTTP 451 fallback: automatically retry WP-JSON REST API when user leaves VPN ON
        val err = htmlRes.exceptionOrNull()
        if (site.siteKey.equals("zardfilm", ignoreCase = true) && err is HttpStatusException && err.code == 451) {
          val base = site.baseUrl.trimEnd('/')
          val wpJsonUrl = "$base/wp-json/wp/v2/posts?categories=46675,48&per_page=20&page=${page.coerceAtLeast(1)}&_embed"
          htmlRes = fetchHtml(wpJsonUrl, referer = referer, accept = "application/json,*/*;q=0.8")
        }

        htmlRes.fold(
          onSuccess = { body ->
            val parsed = OnDeviceAnimeParsers.parseList(site, body, page, isSearch = false)
            if (parsed.error == null && parsed.items.isNotEmpty()) {
              listCache.put(cacheKey, System.currentTimeMillis() to parsed)
              writeDiskEnvelope("list|$cacheKey", serializeListResult(parsed))
            }
            parsed
          },
          onFailure = { e ->
            AnimeListResult(
              items = emptyList(),
              page = page,
              hasNext = false,
              error = e.message ?: "اتصال به سایت ${site.name} برقرار نشد.",
            )
          },
        )
      } finally {
        inFlightLists.remove(cacheKey)
      }
    }
    inFlightLists[cacheKey] = deferred
    deferred.await()
  }

  suspend fun searchSite(
    site: AnimeSiteDto,
    query: String,
    page: Int = 1,
    forceRefresh: Boolean = false,
  ): AnimeListResult = withContext(Dispatchers.IO) {
    val cacheKey = "search|${site.siteKey}|$query|$page"
    if (!forceRefresh) {
      readListCache(cacheKey)?.let { return@withContext it }
    }
    val existing = inFlightLists[cacheKey]
    if (existing != null && !forceRefresh) {
      return@withContext existing.await()
    }
    val deferred = engineScope.async {
      try {
        val targetUrl = AnimeSiteHelpers.buildSearchUrl(site, query, page)
        val isJsonEndpoint = targetUrl.contains("/api/search", true) || targetUrl.contains("/wp-json/", true)
        val htmlRes = fetchHtml(
          url = targetUrl,
          referer = site.baseUrl.trimEnd('/') + "/",
          accept = if (isJsonEndpoint) "application/json,*/*;q=0.8" else "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
        )
        htmlRes.fold(
          onSuccess = { body ->
            val parsed = OnDeviceAnimeParsers.parseList(site, body, page, isSearch = true)
            if (parsed.error == null && parsed.items.isNotEmpty()) {
              listCache.put(cacheKey, System.currentTimeMillis() to parsed)
              writeDiskEnvelope("list|$cacheKey", serializeListResult(parsed))
            }
            parsed
          },
          onFailure = { err ->
            AnimeListResult(
              items = emptyList(),
              page = page,
              hasNext = false,
              error = err.message ?: "جست‌وجو در ${site.name} ناموفق بود.",
            )
          },
        )
      } finally {
        inFlightLists.remove(cacheKey)
      }
    }
    inFlightLists[cacheKey] = deferred
    deferred.await()
  }

  suspend fun searchAllSites(
    sites: List<AnimeSiteDto>,
    query: String,
    page: Int = 1,
  ): AnimeListResult = coroutineScope {
    val cleanSites = sites.filterNot { it.siteKey.equals("movietoon", ignoreCase = true) }
    val results = cleanSites.map { site ->
      async(Dispatchers.IO) {
        searchSite(site, query, page)
      }
    }.awaitAll()

    val merged = mutableListOf<AnimeCardItem>()
    val seen = HashSet<String>()
    for (res in results) {
      for (item in res.items) {
        if (seen.add(item.url)) merged.add(item)
      }
    }
    val err = if (merged.isEmpty()) results.firstNotNullOfOrNull { it.error } else null
    AnimeListResult(
      items = merged,
      page = page,
      hasNext = results.any { it.hasNext },
      error = err,
    )
  }

  suspend fun fetchDetail(
    site: AnimeSiteDto,
    url: String,
    forceRefresh: Boolean = false,
  ): Result<AnimeDetailResult> = withContext(Dispatchers.IO) {
    if (!forceRefresh) {
      readDetailCache(url)?.let { return@withContext Result.success(it) }
    }
    val existing = inFlightDetails[url]
    if (existing != null && !forceRefresh) {
      return@withContext existing.await()
    }
    val deferred = engineScope.async {
      try {
        val htmlRes = fetchHtml(url, referer = site.baseUrl.trimEnd('/') + "/")
        val html = htmlRes.getOrElse { return@async Result.failure(it) }
        var parsed = OnDeviceAnimeParsers.parseDetail(site, url, html)

        // Never cache bot-challenge pages (Anubis / Cloudflare)
        if (OnDeviceAnimeParsers.isBotChallengeNotice(parsed.notice)) {
          return@async Result.success(parsed)
        }

        // Auto-unlock HexDL download box via account-api / cinema-access v2 (handles wp_send_json_success `data` wrapper)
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
                  parseHexdlUnlockHtml(body)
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

        // Auto-extract up to 6 Animex ?dir= directories in parallel (no duplicate stream links)
        if (site.siteKey.equals("animex", ignoreCase = true)) {
          val dirLinks = parsed.downloads.filter { it.isDir }.take(6)
          if (dirLinks.isNotEmpty()) {
            val extractedPairs = coroutineScope {
              dirLinks.map { dir ->
                async(Dispatchers.IO) {
                  dir.url to fetchAnimexDirectory(dir.url, dir.season, dir.quality)
                }
              }.awaitAll()
            }
            val expandedFolderKeys = extractedPairs
              .filter { it.second.isNotEmpty() }
              .map { AnimeSiteHelpers.canonicalAnimexKey(it.first) }
              .toHashSet()
            val extracted = extractedPairs.flatMap { it.second }
            if (extracted.isNotEmpty()) {
              val remainingOriginal = parsed.downloads.filterNot {
                it.isDir && AnimeSiteHelpers.canonicalAnimexKey(it.url) in expandedFolderKeys
              }
              val combinedDl = (remainingOriginal + extracted)
                .distinctBy { AnimeSiteHelpers.canonicalAnimexKey(it.url) }
              val nextNotice = if (combinedDl.any { it.isDir }) parsed.notice else ""
              parsed = parsed.copy(
                downloads = combinedDl,
                streams = emptyList(),
                seasons = AnimeSiteHelpers.buildSeasonBuckets(combinedDl, emptyList()),
                notice = nextNotice,
              )
            }
          } else if (parsed.streams.isNotEmpty()) {
            parsed = parsed.copy(
              streams = emptyList(),
              seasons = AnimeSiteHelpers.buildSeasonBuckets(parsed.downloads, emptyList()),
            )
          }
        }

        detailCache.put(url, System.currentTimeMillis() to parsed)
        writeDiskEnvelope("detail|$url", serializeDetailResult(parsed))
        Result.success(parsed)
      } finally {
        inFlightDetails.remove(url)
      }
    }
    inFlightDetails[url] = deferred
    deferred.await()
  }

  suspend fun fetchAnimexDirectory(
    dirUrl: String,
    fallbackSeason: Int = 1,
    fallbackQuality: String = "HD",
  ): List<AnimeDownloadLink> = withContext(Dispatchers.IO) {
    val html = fetchHtml(dirUrl).getOrNull() ?: return@withContext emptyList()
    OnDeviceAnimeParsers.parseAnimexDirectory(dirUrl, html, fallbackSeason, fallbackQuality)
  }

  internal val NINJA_VOD_M3U8_RE = Regex(
    """https?://vod\d*\.anime-ninja\.(?:com|org)/[^\s"'<>\\]+?\.m3u8(?:\?[^\s"'<>\\]*)?""",
    RegexOption.IGNORE_CASE,
  )
  internal val NINJA_VOD_UUID_RE = Regex(
    """/stream/([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})/master\.m3u8""",
    RegexOption.IGNORE_CASE,
  )
  private val GENERIC_M3U8_RE = Regex(
    """https?://[^\s"'<>\\]+?\.m3u8(?:\?[^\s"'<>\\]*)?""",
    RegexOption.IGNORE_CASE,
  )
  private val DIRECT_MP4_RE = Regex(
    """https?://[^\s"'<>\\]+?\.(?:mp4|mkv)(?:\?[^\s"'<>\\]*)?""",
    RegexOption.IGNORE_CASE,
  )
  private val VTT_SUB_RE = Regex(
    """https?://[^\s"'<>\\]+?\.vtt(?:\?[^\s"'<>\\]*)?""",
    RegexOption.IGNORE_CASE,
  )

  internal fun parseNinjaKeyTokensJson(jsonText: String): Pair<String, List<String>> {
    return runCatching {
      val obj = JSONObject(jsonText.trim())
      val access = obj.optString("playback_access", "preview").trim().ifBlank { "preview" }
      val arr = obj.optJSONArray("keys")
      val tokens = mutableListOf<String>()
      if (arr != null) {
        for (i in 0 until arr.length()) {
          val t = arr.optString(i).trim()
          if (t.isNotBlank() && !t.equals("null", true)) {
            tokens.add(t)
          }
        }
      }
      access to tokens
    }.getOrDefault("locked" to emptyList())
  }

  internal fun pickBestAnimenubStreamUrl(candidates: List<String>): String? {
    val clean = candidates.map { AnimeSiteHelpers.fixDoubleSlash(it.trim()) }
      .filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
      .filterNot { it.contains("trailer", true) || it.contains("teaser", true) || it.contains(".apk", true) }
    if (clean.isEmpty()) return null
    return clean.firstOrNull { it.contains(".m3u8", true) }
      ?: clean.firstOrNull { it.contains(".mp4", true) }
      ?: clean.firstOrNull { it.contains("gamenub.ir", true) && it.contains(".mkv", true) && !it.contains("x265", true) }
      ?: clean.firstOrNull { it.contains("gamenub.ir", true) && it.contains(".mkv", true) }
      ?: clean.firstOrNull { it.contains(".mkv", true) && !it.contains("x265", true) }
      ?: clean.firstOrNull()
  }

  suspend fun resolveAnimenubStream(
    playOnlineUrl: String,
    referer: String,
  ): Pair<String, String>? = withContext(Dispatchers.IO) {
    val cleanUrl = playOnlineUrl.trim()
    if (!cleanUrl.startsWith("http://", true) && !cleanUrl.startsWith("https://", true)) {
      return@withContext null
    }
    val html = fetchHtml(cleanUrl, referer = referer.ifBlank { null }).getOrNull() ?: return@withContext null
    val unescaped = html
      .replace("\\/", "/")
      .replace("\\u002F", "/")
      .replace("\\u002f", "/")
      .replace("&amp;", "&")
    val mediaCandidates = Regex(
      """https?://[^\s"'<>\\]+\.(?:m3u8|mp4|mkv)(?:\?[^\s"'<>\\]*)?""",
      RegexOption.IGNORE_CASE,
    ).findAll(unescaped).map { it.value }.toList()
    val bestMedia = pickBestAnimenubStreamUrl(mediaCandidates) ?: return@withContext null
    val vtt = VTT_SUB_RE.findAll(unescaped)
      .map { AnimeSiteHelpers.fixDoubleSlash(it.value) }
      .firstOrNull {
        !it.contains("thumb", true) &&
          !it.contains("sprite", true) &&
          !it.contains("storyboard", true)
      }
      .orEmpty()
    bestMedia to vtt
  }

  internal fun extractOrigin(rawUrl: String): String {
    return runCatching {
      val uri = java.net.URI(rawUrl.trim())
      if (!uri.scheme.isNullOrBlank() && !uri.host.isNullOrBlank()) "${uri.scheme}://${uri.host}" else ""
    }.getOrDefault("")
  }

  private fun checkNinjaHlsKeyProtected(m3u8Url: String, referer: String): Boolean {
    if (m3u8Url.isBlank()) return false
    val origin = extractOrigin(referer).ifBlank { "https://watch.anime-ninja.org" }
    val master = fetchHtml(m3u8Url, referer = referer, origin = origin).getOrNull() ?: return false
    if (master.contains("animeninja-key://", ignoreCase = true)) return true
    val firstVariantLine = master.lineSequence()
      .map { it.trim() }
      .firstOrNull { it.isNotEmpty() && !it.startsWith("#") && it.contains(".m3u8", ignoreCase = true) }
      ?: return false
    val variantUrl = AnimeSiteHelpers.resolveUrl(m3u8Url, firstVariantLine)
    if (variantUrl.isBlank() || variantUrl == m3u8Url) return false
    val variant = fetchHtml(variantUrl, referer = referer, origin = origin).getOrNull() ?: return false
    return variant.contains("animeninja-key://", ignoreCase = true)
  }

  suspend fun resolveAnimeNinjaStream(watchUrl: String): ResolvedNinjaStream? = withContext(Dispatchers.IO) {
    val cleanUrl = watchUrl.trim()
    if (!cleanUrl.startsWith("http://", true) && !cleanUrl.startsWith("https://", true)) {
      return@withContext null
    }
    val effectiveOrigin = extractOrigin(cleanUrl).ifBlank { "https://watch.anime-ninja.org" }
    val referer = "$effectiveOrigin/"
    val html = fetchHtml(cleanUrl, referer = referer, origin = effectiveOrigin).getOrNull() ?: return@withContext null
    val unescaped = html
      .replace("\\/", "/")
      .replace("\\u002F", "/")
      .replace("\\u002f", "/")
      .replace("&amp;", "&")
    val m3u8 = NINJA_VOD_M3U8_RE.find(unescaped)?.value
      ?: GENERIC_M3U8_RE.find(unescaped)?.value
    val directMp4 = DIRECT_MP4_RE.findAll(unescaped)
      .map { it.value }
      .firstOrNull { !it.contains("trailer", true) && !it.contains("preview", true) && !it.contains(".apk", true) }
      .orEmpty()
    if (m3u8.isNullOrBlank() && directMp4.isBlank()) return@withContext null
    val vtt = VTT_SUB_RE.findAll(unescaped)
      .map { it.value }
      .firstOrNull {
        !it.contains("thumb", true) &&
          !it.contains("sprite", true) &&
          !it.contains("storyboard", true)
      }
      .orEmpty()
    val fixedM3u8 = m3u8?.let { AnimeSiteHelpers.fixDoubleSlash(it) }.orEmpty()

    var playbackAccess = "full"
    val guestKeyBytes = linkedMapOf<Int, ByteArray>()
    var isKeyProtected = false

    if (directMp4.isBlank() && fixedM3u8.isNotBlank()) {
      // ALWAYS fetch key tokens whenever master.m3u8 has a VOD UUID (never skip on a fragile pre-check!)
      val videoUuid = NINJA_VOD_UUID_RE.find(fixedM3u8)?.groupValues?.get(1).orEmpty()
      if (videoUuid.isNotBlank()) {
        val tokensJson = fetchHtml(
          url = "$effectiveOrigin/api/vod/$videoUuid/key-tokens",
          referer = cleanUrl,
          accept = "application/json",
          origin = effectiveOrigin,
        ).getOrNull()
        if (!tokensJson.isNullOrBlank()) {
          val (access, tokens) = parseNinjaKeyTokensJson(tokensJson)
          playbackAccess = access
          // Strictly fetch ONLY keys officially returned to guest users (never bypass member-only keys)
          tokens.forEachIndexed { idx, token ->
            val encoded = URLEncoder.encode(token, "UTF-8")
            val keyBytes = fetchBytes(
              url = "$effectiveOrigin/api/vod-key?t=$encoded",
              referer = cleanUrl,
              origin = effectiveOrigin,
            )
            if (keyBytes != null && keyBytes.size == 16) {
              guestKeyBytes[idx] = keyBytes
            }
          }
        }
      }
      isKeyProtected = guestKeyBytes.isNotEmpty() || checkNinjaHlsKeyProtected(fixedM3u8, referer = referer)
      if (isKeyProtected && guestKeyBytes.isEmpty()) {
        playbackAccess = "locked"
      }
    }

    ResolvedNinjaStream(
      m3u8Url = fixedM3u8,
      subtitleUrl = if (vtt.isNotBlank()) AnimeSiteHelpers.fixDoubleSlash(vtt) else "",
      directMp4Url = if (directMp4.isNotBlank()) AnimeSiteHelpers.fixDoubleSlash(directMp4) else "",
      keyProtected = isKeyProtected,
      playbackAccess = playbackAccess,
      guestKeyBytes = guestKeyBytes,
    )
  }

  internal fun parseHexdlUnlockHtml(jsonBody: String): String {
    return runCatching {
      val root = JSONObject(jsonBody)
      // HexDL wraps response inside wp_send_json_success `data` object!
      val dataObj = root.optJSONObject("data") ?: root
      if (dataObj.optBoolean("allowed", false)) {
        val dlHtml = dataObj.optString("download_html").takeIf { it.isNotBlank() && !it.equals("null", true) }.orEmpty()
        val heroHtml = dataObj.optString("hero_html").takeIf { it.isNotBlank() && !it.equals("null", true) }.orEmpty()
        "$heroHtml\n$dlHtml".trim()
      } else {
        ""
      }
    }.getOrDefault("")
  }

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
              if (u.startsWith("http", true)) {
                sub = u
                break
              }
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

      // If playback only returned a GapFilm redirect URL, resolve it cleanly via GapfilmMediaResolver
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

  fun clearCache() {
    listCache.evictAll()
    detailCache.evictAll()
    val dir = diskCacheDir ?: return
    synchronized(diskLock) {
      runCatching {
        dir.listFiles()?.forEach { runCatching { it.delete() } }
      }
    }
  }
}
