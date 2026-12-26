package com.example.data.anime

import android.util.LruCache
import com.example.data.model.AnimeCardItem
import com.example.data.model.AnimeDetailResult
import com.example.data.model.AnimeDownloadLink
import com.example.data.model.AnimeListResult
import com.example.data.model.AnimeSiteDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

import com.example.data.model.AnimeStreamLink

data class ResolvedNinjaStream(
  val m3u8Url: String,
  val subtitleUrl: String = "",
  val directMp4Url: String = "",
  val keyProtected: Boolean = false,
)

/**
 * 100% On-Device Anime Extraction Engine.
 * NEVER touches best-zone.ir — all requests go directly from the user's phone IP
 * with zero Cardinal Authorization header, Chrome UA, and Iranian Accept-Language.
 */
object OnDeviceAnimeEngine {

  private const val LIST_CACHE_TTL_MS = 4L * 60L * 1000L
  private const val DETAIL_CACHE_TTL_MS = 10L * 60L * 1000L
  private const val CHROME_UA =
    "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

  private val client: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(15, TimeUnit.SECONDS)
      .writeTimeout(15, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .build()
  }

  private val listCache = LruCache<String, Pair<Long, AnimeListResult>>(24)
  private val detailCache = LruCache<String, Pair<Long, AnimeDetailResult>>(20)

  private fun fetchHtml(url: String, referer: String? = null): Result<String> = runCatching {
    val req = Request.Builder()
      .url(url)
      .header("User-Agent", CHROME_UA)
      .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
      .header("Accept-Language", "fa-IR,fa;q=0.9,en;q=0.8")
      .apply {
        if (!referer.isNullOrBlank()) header("Referer", referer)
      }
      .get()
      .build()

    client.newCall(req).execute().use { resp ->
      if (!resp.isSuccessful) {
        throw IllegalStateException("خطای سرور سایت (کد ${resp.code})")
      }
      resp.body?.string().orEmpty()
    }
  }

  suspend fun fetchList(
    site: AnimeSiteDto,
    page: Int = 1,
    genreKey: String = "all",
    forceRefresh: Boolean = false,
  ): AnimeListResult = withContext(Dispatchers.IO) {
    val cacheKey = "${site.siteKey}|$genreKey|$page"
    if (!forceRefresh) {
      listCache.get(cacheKey)?.let { (ts, cached) ->
        if (System.currentTimeMillis() - ts < LIST_CACHE_TTL_MS) return@withContext cached
      }
    }
    val targetUrl = AnimeSiteHelpers.buildListUrl(site, page, genreKey)
    val htmlRes = fetchHtml(targetUrl, referer = site.baseUrl.trimEnd('/') + "/")
    htmlRes.fold(
      onSuccess = { html ->
        val parsed = OnDeviceAnimeParsers.parseList(site, html, page, isSearch = false)
        listCache.put(cacheKey, System.currentTimeMillis() to parsed)
        parsed
      },
      onFailure = { err ->
        AnimeListResult(
          items = emptyList(),
          page = page,
          hasNext = false,
          error = err.message ?: "اتصال به سایت ${site.name} برقرار نشد.",
        )
      },
    )
  }

  suspend fun searchSite(
    site: AnimeSiteDto,
    query: String,
    page: Int = 1,
    forceRefresh: Boolean = false,
  ): AnimeListResult = withContext(Dispatchers.IO) {
    val cacheKey = "search|${site.siteKey}|$query|$page"
    if (!forceRefresh) {
      listCache.get(cacheKey)?.let { (ts, cached) ->
        if (System.currentTimeMillis() - ts < LIST_CACHE_TTL_MS) return@withContext cached
      }
    }
    val targetUrl = AnimeSiteHelpers.buildSearchUrl(site, query, page)
    val htmlRes = fetchHtml(targetUrl, referer = site.baseUrl.trimEnd('/') + "/")
    htmlRes.fold(
      onSuccess = { html ->
        val parsed = OnDeviceAnimeParsers.parseList(site, html, page, isSearch = true)
        listCache.put(cacheKey, System.currentTimeMillis() to parsed)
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
      detailCache.get(url)?.let { (ts, cached) ->
        if (System.currentTimeMillis() - ts < DETAIL_CACHE_TTL_MS) return@withContext Result.success(cached)
      }
    }
    val htmlRes = fetchHtml(url, referer = site.baseUrl.trimEnd('/') + "/")
    val html = htmlRes.getOrElse { return@withContext Result.failure(it) }
    var parsed = OnDeviceAnimeParsers.parseDetail(site, url, html)

    // Auto-extract up to 3 Animex ?dir= directories in parallel directly on the user's phone
    if (site.siteKey.equals("animex", ignoreCase = true)) {
      val dirLinks = parsed.downloads.filter { it.isDir }.take(3)
      if (dirLinks.isNotEmpty()) {
        val extracted = coroutineScope {
          dirLinks.map { dir ->
            async(Dispatchers.IO) {
              fetchAnimexDirectory(dir.url, dir.season, dir.quality)
            }
          }.awaitAll().flatten()
        }
        if (extracted.isNotEmpty()) {
          val combinedDl = (parsed.downloads + extracted).distinctBy { it.url }
          val existingStreamUrls = parsed.streams.map { it.url }.toHashSet()
          val extraStreams = extracted
            .filter { !it.isDir && it.url !in existingStreamUrls }
            .map { dl ->
              AnimeStreamLink(
                label = "${dl.seasonLabel} • ${dl.episodeLabel} — پخش مستقیم (${dl.quality})",
                quality = dl.quality,
                season = dl.season,
                seasonLabel = dl.seasonLabel,
                episode = dl.episode,
                episodeLabel = dl.episodeLabel,
                thumbnail = parsed.poster,
                url = dl.url,
                playerType = "video",
              )
            }
          val combinedSt = (parsed.streams + extraStreams).distinctBy { it.url }
          parsed = parsed.copy(
            downloads = combinedDl,
            streams = combinedSt,
            seasons = AnimeSiteHelpers.buildSeasonBuckets(combinedDl, combinedSt),
          )
        }
      }
    }

    detailCache.put(url, System.currentTimeMillis() to parsed)
    Result.success(parsed)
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

  private suspend fun checkNinjaHlsKeyProtected(m3u8Url: String): Boolean {
    if (m3u8Url.isBlank()) return false
    val ninjaReferer = "https://www.anime-ninja.com/"
    val master = fetchHtml(m3u8Url, referer = ninjaReferer).getOrNull() ?: return false
    if (master.contains("animeninja-key://", ignoreCase = true)) return true
    val firstVariantLine = master.lineSequence()
      .map { it.trim() }
      .firstOrNull { it.isNotEmpty() && !it.startsWith("#") && it.contains(".m3u8", ignoreCase = true) }
      ?: return false
    val variantUrl = AnimeSiteHelpers.resolveUrl(m3u8Url, firstVariantLine)
    if (variantUrl.isBlank() || variantUrl == m3u8Url) return false
    val variant = fetchHtml(variantUrl, referer = ninjaReferer).getOrNull() ?: return false
    return variant.contains("animeninja-key://", ignoreCase = true)
  }

  suspend fun resolveAnimeNinjaStream(watchUrl: String): ResolvedNinjaStream? = withContext(Dispatchers.IO) {
    val cleanUrl = watchUrl.trim()
    if (!cleanUrl.startsWith("http://", true) && !cleanUrl.startsWith("https://", true)) {
      return@withContext null
    }
    val referer = runCatching {
      val uri = android.net.Uri.parse(cleanUrl)
      if (!uri.scheme.isNullOrBlank() && !uri.host.isNullOrBlank()) "${uri.scheme}://${uri.host}/" else null
    }.getOrNull()
    val html = fetchHtml(cleanUrl, referer = referer).getOrNull() ?: return@withContext null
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
    val isKeyProtected = if (directMp4.isBlank() && fixedM3u8.isNotBlank()) {
      checkNinjaHlsKeyProtected(fixedM3u8)
    } else {
      false
    }
    ResolvedNinjaStream(
      m3u8Url = fixedM3u8,
      subtitleUrl = if (vtt.isNotBlank()) AnimeSiteHelpers.fixDoubleSlash(vtt) else "",
      directMp4Url = if (directMp4.isNotBlank()) AnimeSiteHelpers.fixDoubleSlash(directMp4) else "",
      keyProtected = isKeyProtected,
    )
  }

  fun clearCache() {
    listCache.evictAll()
    detailCache.evictAll()
  }
}
