package com.example.data.media

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request

data class ResolvedVideoUrl(
  val directUrl: String,
  val referer: String? = null,
  val wasHtmlWrapper: Boolean = false,
)

/**
 * Detects HTML wrapper pages around a direct video file (e.g.
 * `<html><body><video><source src="https://...mp4" type="video/mp4"></video></body></html>`)
 * and extracts the underlying streamable/downloadable media URL with an appropriate Referer header.
 * Network/timeout failures are NEVER cached so subsequent retries always probe freshly.
 */
object HtmlVideoUrlResolver {
  private const val CACHE_TTL_MS = 10L * 60L * 1000L
  private const val MAX_HTML_BYTES = 256 * 1024
  private const val BROWSER_UA =
    "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

  private val resolvedCache = ConcurrentHashMap<String, Pair<Long, ResolvedVideoUrl>>()

  private val DIRECT_VIDEO_EXTENSIONS =
    setOf(".mp4", ".m4v", ".webm", ".mkv", ".mov", ".3gp", ".m3u8", ".mpd")

  private val SOURCE_TAG_REGEX =
    Regex("<source\\b[^>]*?\\b(?:src|data-src)\\s*=\\s*(?:\"([^\"]+)\"|'([^']+)'|([^\\s>]+))", RegexOption.IGNORE_CASE)
  private val VIDEO_TAG_REGEX =
    Regex("<video\\b[^>]*?\\b(?:src|data-src)\\s*=\\s*(?:\"([^\"]+)\"|'([^']+)'|([^\\s>]+))", RegexOption.IGNORE_CASE)
  private val OG_VIDEO_REGEX =
    Regex(
      "<meta\\b[^>]*?(?:property|name)\\s*=\\s*[\"'](?:og:video:secure_url|og:video:url|og:video|twitter:player:stream)[\"'][^>]*?\\bcontent\\s*=\\s*[\"']([^\"']+)[\"']",
      RegexOption.IGNORE_CASE,
    )
  private val OG_VIDEO_REV_REGEX =
    Regex(
      "<meta\\b[^>]*?\\bcontent\\s*=\\s*[\"']([^\"']+)[\"'][^>]*?(?:property|name)\\s*=\\s*[\"'](?:og:video:secure_url|og:video:url|og:video|twitter:player:stream)[\"']",
      RegexOption.IGNORE_CASE,
    )
  private val DIRECT_MEDIA_REGEX =
    Regex("https?://[^\\s\"'<>]+?\\.(?:mp4|m4v|webm|mkv|mov|3gp|m3u8|mpd)(?:\\?[^\\s\"'<>]*)?", RegexOption.IGNORE_CASE)
  private val META_REFRESH_REGEX =
    Regex("<meta\\b[^>]*?http-equiv\\s*=\\s*[\"']?refresh[\"']?[^>]*?content\\s*=\\s*[\"'][^\"']*?url\\s*=\\s*([^\"'>\\s]+)", RegexOption.IGNORE_CASE)
  private val JS_LOCATION_REGEX =
    Regex("(?:window\\.)?location(?:\\.href|\\.replace|\\.assign)?\\s*(?:=|\\()\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
  private val DOWNLOAD_ANCHOR_REGEX =
    Regex("<a\\b[^>]*?\\bdownload\\b[^>]*?\\bhref\\s*=\\s*(?:\"([^\"]+)\"|'([^']+)'|([^\\s>]+))|<a\\b[^>]*?\\bhref\\s*=\\s*(?:\"([^\"]+)\"|'([^']+)'|([^\\s>]+))[^>]*?\\bdownload\\b", RegexOption.IGNORE_CASE)
  private val ARCHIVE_OR_VIDEO_ANCHOR_REGEX =
    Regex("<a\\b[^>]*?\\bhref\\s*=\\s*(?:\"([^\"]+?\\.(?:mkv|mp4|avi|mov|webm|zip|rar)(?:\\?[^\"]*)?)\"|'([^']+?\\.(?:mkv|mp4|avi|mov|webm|zip|rar)(?:\\?[^']*)?)')", RegexOption.IGNORE_CASE)
  private val JSON_DOWNLOAD_URL_REGEX =
    Regex("\"(?:download_url|direct_url|file_url)\"\\s*:\\s*\"(https?:\\\\?/\\\\?/[^\"\\s]+)\"", RegexOption.IGNORE_CASE)

  private sealed interface ProbeOutcome {
    data class DirectMedia(val finalUrl: String, val referer: String?, val wasWrapper: Boolean) : ProbeOutcome
    data class ExtractedVideo(val videoUrl: String, val referer: String) : ProbeOutcome
    data object FailedOrTimeout : ProbeOutcome
  }

  fun isDirectVideoUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val clean = url.substringBefore('#').substringBefore('?').trim().lowercase()
    return DIRECT_VIDEO_EXTENSIONS.any { clean.endsWith(it) }
  }

  fun looksLikeHtml(bytes: ByteArray, length: Int = bytes.size): Boolean {
    if (length <= 0) return false
    val cap = minOf(length, 512)
    val head = String(bytes, 0, cap, Charsets.UTF_8).trimStart('\uFEFF', ' ', '\t', '\r', '\n').lowercase()
    return head.startsWith("<!doctype") ||
      head.startsWith("<html") ||
      head.startsWith("<head") ||
      head.startsWith("<body") ||
      head.startsWith("<video")
  }

  fun isHtmlContentType(contentType: String?): Boolean {
    val ct = contentType?.lowercase() ?: return false
    return ct.contains("text/html") || ct.contains("application/xhtml")
  }

  fun extractDirectVideoUrl(html: String, baseUrl: String): String? {
    if (html.isBlank()) return null
    val base = baseUrl.toHttpUrlOrNull()

    fun normalize(raw: String?): String? {
      val trimmed =
        raw?.trim()
          ?.replace("&amp;", "&")
          ?.replace("&#x2F;", "/")
          ?.replace("&#47;", "/")
          ?.takeIf { it.isNotBlank() }
          ?: return null
      val resolved =
        if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
          trimmed
        } else if (trimmed.startsWith("//")) {
          "${base?.scheme ?: "https"}:$trimmed"
        } else {
          base?.resolve(trimmed)?.toString() ?: return null
        }
      return resolved.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
    }

    fun isAcceptableRedirectTarget(candidate: String): Boolean {
      val low = candidate.lowercase()
      if (low.contains(".apk") || low.contains("trailer") || low.contains("teaser") || low.contains("/login") || low.contains("/register") || low.contains("/account")) {
        return false
      }
      val candHttp = candidate.toHttpUrlOrNull() ?: return false
      val path = candHttp.encodedPath
      // Avoid bouncing back to site homepage
      if (path.isBlank() || path == "/") {
        if (candHttp.query.isNullOrBlank()) return false
      }
      return true
    }

    SOURCE_TAG_REGEX.find(html)?.let { m ->
      val cand = m.groupValues[1].ifBlank { m.groupValues[2] }.ifBlank { m.groupValues[3] }
      normalize(cand)?.let { return it }
    }
    VIDEO_TAG_REGEX.find(html)?.let { m ->
      val cand = m.groupValues[1].ifBlank { m.groupValues[2] }.ifBlank { m.groupValues[3] }
      normalize(cand)?.let { return it }
    }
    OG_VIDEO_REGEX.find(html)?.let { m ->
      normalize(m.groupValues[1])?.let { return it }
    }
    OG_VIDEO_REV_REGEX.find(html)?.let { m ->
      normalize(m.groupValues[1])?.let { return it }
    }
    JSON_DOWNLOAD_URL_REGEX.find(html)?.let { m ->
      val unescaped = m.groupValues[1].replace("\\/", "/")
      normalize(unescaped)?.takeIf(::isAcceptableRedirectTarget)?.let { return it }
    }
    DOWNLOAD_ANCHOR_REGEX.findAll(html).forEach { m ->
      val cand = (1..6).firstNotNullOfOrNull { idx -> m.groupValues.getOrNull(idx)?.takeIf { it.isNotBlank() } }
      normalize(cand)?.takeIf(::isAcceptableRedirectTarget)?.let { return it }
    }
    ARCHIVE_OR_VIDEO_ANCHOR_REGEX.findAll(html).forEach { m ->
      val cand = m.groupValues[1].ifBlank { m.groupValues[2] }
      normalize(cand)?.takeIf(::isAcceptableRedirectTarget)?.let { return it }
    }
    DIRECT_MEDIA_REGEX.findAll(html).forEach { m ->
      normalize(m.value)?.takeIf(::isAcceptableRedirectTarget)?.let { return it }
    }
    META_REFRESH_REGEX.find(html)?.let { m ->
      normalize(m.groupValues[1])?.takeIf(::isAcceptableRedirectTarget)?.let { return it }
    }
    JS_LOCATION_REGEX.findAll(html).forEach { m ->
      normalize(m.groupValues[1])?.takeIf(::isAcceptableRedirectTarget)?.let { return it }
    }
    return null
  }

  fun originForUrl(url: String?): String? {
    val http = url?.toHttpUrlOrNull() ?: return null
    val portPart =
      if ((http.scheme == "https" && http.port == 443) || (http.scheme == "http" && http.port == 80)) {
        ""
      } else {
        ":${http.port}"
      }
    return "${http.scheme}://${http.host}$portPart"
  }

  suspend fun resolveIfNeeded(
    url: String,
    baseClient: OkHttpClient,
    maxHops: Int = 2,
    forceRefresh: Boolean = false,
  ): ResolvedVideoUrl = withContext(Dispatchers.IO) {
    if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) {
      return@withContext ResolvedVideoUrl(url)
    }

    val now = System.currentTimeMillis()
    if (!forceRefresh) {
      resolvedCache[url]?.let { (ts, cached) ->
        if (now - ts < CACHE_TTL_MS) return@withContext cached
      }
    }

    val probeClient =
      baseClient
        .newBuilder()
        .dns(Ipv4FirstDns)
        .protocols(listOf(Protocol.HTTP_1_1))
        .connectTimeout(45, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    var currentUrl = url
    var referer: String? = null
    var wasWrapper = false
    var cacheableResult: ResolvedVideoUrl? = null

    for (hop in 0 until maxHops) {
      val req =
        Request.Builder()
          .url(currentUrl)
          .header("User-Agent", BROWSER_UA)
          .header("Accept", "*/*")
          .header("Accept-Encoding", "identity")
          .header("Range", "bytes=0-32767")
          .apply {
            if (!referer.isNullOrBlank()) header("Referer", referer)
          }
          .build()

      val outcome: ProbeOutcome =
        try {
          probeClient.newCall(req).execute().use { res ->
            val code = res.code
            if (code >= 500 || code == 408 || code == 429) {
              return@use ProbeOutcome.FailedOrTimeout
            }
            if (!res.isSuccessful && code != 206) {
              return@use ProbeOutcome.FailedOrTimeout
            }

            val finalUrl = res.request.url.toString()
            val ct = res.header("Content-Type")
            val isHtmlHeader = isHtmlContentType(ct)
            val isVideoHeader = ct?.lowercase()?.let {
              it.startsWith("video/") || it.contains("octet-stream") || it.contains("mpegurl") || it.contains("dash+xml")
            } == true

            if (isVideoHeader && !isHtmlHeader) {
              return@use ProbeOutcome.DirectMedia(finalUrl, referer, wasWrapper)
            }

            val body = res.body ?: return@use ProbeOutcome.FailedOrTimeout
            val bytes = ByteArray(minOf(MAX_HTML_BYTES, 64 * 1024))
            var read = 0
            body.byteStream().use { ins ->
              while (read < bytes.size) {
                val n = ins.read(bytes, read, bytes.size - read)
                if (n <= 0) break
                read += n
              }
            }
            if (read <= 0) return@use ProbeOutcome.FailedOrTimeout
            if (!isHtmlHeader && !looksLikeHtml(bytes, read)) {
              return@use ProbeOutcome.DirectMedia(finalUrl, referer, wasWrapper)
            }

            val html = String(bytes, 0, read, Charsets.UTF_8)
            val extracted = extractDirectVideoUrl(html, finalUrl)
            if (extracted != null && extracted != finalUrl) {
              ProbeOutcome.ExtractedVideo(extracted, finalUrl)
            } else {
              ProbeOutcome.FailedOrTimeout
            }
          }
        } catch (ce: CancellationException) {
          throw ce
        } catch (_: Throwable) {
          ProbeOutcome.FailedOrTimeout
        }

      when (outcome) {
        is ProbeOutcome.ExtractedVideo -> {
          referer = outcome.referer
          currentUrl = outcome.videoUrl
          wasWrapper = true
          cacheableResult = ResolvedVideoUrl(currentUrl, referer, true)
          if (isDirectVideoUrl(currentUrl) || DIRECT_MEDIA_REGEX.matches(currentUrl)) break
        }
        is ProbeOutcome.DirectMedia -> {
          currentUrl = outcome.finalUrl
          cacheableResult = ResolvedVideoUrl(currentUrl, outcome.referer, outcome.wasWrapper)
          break
        }
        ProbeOutcome.FailedOrTimeout -> {
          // Do NOT cache failed/timed-out probes so subsequent retries can probe again.
          break
        }
      }
    }

    if (cacheableResult != null) {
      resolvedCache[url] = now to cacheableResult
      cacheableResult
    } else if (wasWrapper) {
      val fallback = ResolvedVideoUrl(currentUrl, referer, true)
      resolvedCache[url] = now to fallback
      fallback
    } else {
      ResolvedVideoUrl(url, referer = null, wasHtmlWrapper = false)
    }
  }
}
