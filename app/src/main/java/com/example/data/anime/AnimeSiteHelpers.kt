package com.example.data.anime

import android.net.Uri
import android.util.Base64
import com.example.data.model.AnimeDownloadLink
import com.example.data.model.AnimeEpisodeBucket
import com.example.data.model.AnimeGenreOption
import com.example.data.model.AnimeSeasonBucket
import com.example.data.model.AnimeSiteDto
import com.example.data.model.AnimeStreamLink
import java.net.URLDecoder
import java.net.URLEncoder

object AnimeSiteHelpers {

  val SHARED_GENRES: List<AnimeGenreOption> = listOf(
    AnimeGenreOption("all", "همه", "🔥"),
    AnimeGenreOption("comedy", "کمدی", "😂"),
    AnimeGenreOption("action", "اکشن", "⚔️"),
    AnimeGenreOption("fantasy", "فانتزی", "🧙"),
    AnimeGenreOption("adventure", "ماجراجویی", "🗺️"),
    AnimeGenreOption("romance", "عاشقانه", "💖"),
    AnimeGenreOption("isekai", "ایسکای", "🌀"),
    AnimeGenreOption("drama", "درام", "🎭"),
    AnimeGenreOption("supernatural", "ماوراءطبیعی", "👻"),
    AnimeGenreOption("mystery", "رازآلود", "🕵️"),
    AnimeGenreOption("sci_fi", "علمی‌تخیلی", "🚀"),
    AnimeGenreOption("horror", "ترسناک", "😱"),
    AnimeGenreOption("shounen", "شونن", "⚡"),
    AnimeGenreOption("sports", "ورزشی", "⚽"),
  )

  val ANIME_NINJA_COLLECTIONS: List<AnimeGenreOption> = listOf(
    AnimeGenreOption("all", "ترند شده", "🔥"),
    AnimeGenreOption("new_ep", "قسمت جدید", "🆕"),
    AnimeGenreOption("fresh", "تازه‌ها", "✨"),
    AnimeGenreOption("popular", "معروف‌ها", "⭐"),
  )

  val SPOTLIGHT_GENRE_CARDS: List<AnimeGenreOption> = listOf(
    AnimeGenreOption("comedy", "کمدی", "😂"),
    AnimeGenreOption("action", "اکشن", "⚔️"),
    AnimeGenreOption("fantasy", "فانتزی", "🧙"),
    AnimeGenreOption("romance", "عاشقانه", "💖"),
    AnimeGenreOption("isekai", "ایسکای", "🌀"),
    AnimeGenreOption("adventure", "ماجراجویی", "🗺️"),
  )

  private val ANIMEX_PERSIAN_GENRES: Map<String, String> = mapOf(
    "comedy" to "کمدی",
    "action" to "اکشن",
    "fantasy" to "فانتزی",
    "adventure" to "ماجراجویی",
    "romance" to "عاشقانه",
    "isekai" to "ایسکای",
    "drama" to "درام",
    "supernatural" to "ماورا-طبیعی",
    "mystery" to "رازآلود",
    "sci_fi" to "علمی-تخیلی",
    "horror" to "ترسناک",
    "shounen" to "پسرانه",
    "sports" to "ورزشی",
  )

  fun genresForSite(siteKey: String): List<AnimeGenreOption> = when (siteKey.lowercase()) {
    "anime_ninja" -> ANIME_NINJA_COLLECTIONS
    "animster" -> listOf(
      AnimeGenreOption("all", "همه انیمه‌ها", "🔥"),
      AnimeGenreOption("movie", "انیمه سینمایی", "🎬"),
    ) + SHARED_GENRES.filter { it.key != "all" }
    "animenub" -> listOf(
      AnimeGenreOption("all", "همه سریال‌ها", "🔥"),
      AnimeGenreOption("movie", "سینمایی‌ها", "🎬"),
    ) + SHARED_GENRES.filter { it.key != "all" }
    else -> SHARED_GENRES
  }

  private fun genreEnSlug(siteKey: String, genreKey: String): String {
    val k = genreKey.lowercase()
    return when (siteKey.lowercase()) {
      "f2mtv" -> when (k) {
        "sports" -> "sport"
        "isekai" -> "fantasy"
        "shounen" -> "action"
        "sci_fi" -> "sci-fi"
        else -> k
      }
      "animenub" -> when (k) {
        "shounen" -> "boys"
        "sci_fi" -> "sci-fi"
        else -> k
      }
      else -> when (k) {
        "sci_fi" -> "sci-fi"
        else -> k
      }
    }
  }

  fun buildListUrl(site: AnimeSiteDto, page: Int, genreKey: String): String {
    val base = site.baseUrl.trimEnd('/')
    val safePage = page.coerceAtLeast(1)
    val key = site.siteKey.lowercase()
    val g = genreKey.lowercase().ifBlank { "all" }

    return when (key) {
      "anime_ninja" -> {
        val path = when (g) {
          "new_ep" -> "/category/%D9%82%D8%B3%D9%85%D8%AA-%D8%AC%D8%AF%DB%8C%D8%AF"
          "fresh" -> "/category/%D8%AA%D8%A7%D8%B2%D9%87%E2%80%8C%D9%87%D8%A7"
          "popular" -> "/category/%D9%85%D8%B9%D8%B1%D9%88%D9%81"
          else -> "/category/%D8%AA%D8%B1%D9%86%D8%AF"
        }
        if (safePage <= 1) "$base$path" else "$base$path?page=$safePage"
      }
      "animster" -> {
        when (g) {
          "all" -> "$base/archive/type/anime?page=$safePage"
          "movie" -> if (safePage <= 1) "$base/archive/type/anime-movie" else "$base/archive/type/anime-movie?page=$safePage"
          else -> "$base/archive/genre/${genreEnSlug(key, g)}?page=$safePage"
        }
      }
      "animex" -> {
        if (g == "all") {
          if (safePage <= 1) "$base/anime/" else "$base/anime/page/$safePage/"
        } else {
          val fa = ANIMEX_PERSIAN_GENRES[g] ?: g
          val enc = URLEncoder.encode(fa, "UTF-8")
          if (safePage <= 1) "$base/genrea/$enc/" else "$base/genrea/$enc/page/$safePage/"
        }
      }
      "f2mtv" -> {
        if (g == "all") {
          if (safePage <= 1) "$base/category/anime-series/" else "$base/category/anime-series/page/$safePage/"
        } else {
          val slug = genreEnSlug(key, g)
          if (safePage <= 1) "$base/genres/$slug/" else "$base/genres/$slug/page/$safePage/"
        }
      }
      "animenub" -> {
        when (g) {
          "all" -> {
            val lp = site.listPath.trim().let { if (it.isBlank() || it == "/") "/category/series" else if (it.startsWith("/")) it else "/$it" }.trimEnd('/')
            if (safePage <= 1) "$base$lp" else "$base$lp/page/$safePage/"
          }
          "movie" -> if (safePage <= 1) "$base/category/movie" else "$base/category/movie/page/$safePage/"
          else -> {
            val slug = genreEnSlug(key, g)
            if (safePage <= 1) "$base/genre/$slug" else "$base/genre/$slug/page/$safePage/"
          }
        }
      }
      "hexdl", "zardfilm" -> {
        if (g == "all") {
          val defaultPath = if (key == "zardfilm") "/series/category/anime/" else "/category/anime/"
          val lp = site.listPath.trim()
            .let { if (it.isBlank() || it == "/") defaultPath else if (it.startsWith("/")) it else "/$it" }
            .trimEnd('/')
          if (safePage <= 1) "$base$lp/" else "$base$lp/page/$safePage/"
        } else {
          val slug = genreEnSlug(key, g)
          if (safePage <= 1) "$base/genre/$slug/" else "$base/genre/$slug/page/$safePage/"
        }
      }
      else -> {
        val listPath = site.listPath.ifBlank { "/" }.let { if (it.startsWith("/")) it else "/$it" }
        val fullList = "$base$listPath"
        if (safePage <= 1) fullList
        else site.pagePattern
          .replace("{base}", base)
          .replace("{list}", if (fullList.endsWith("/")) fullList else "$fullList/")
          .replace("{page}", safePage.toString())
      }
    }
  }

  fun buildSearchUrl(site: AnimeSiteDto, query: String, page: Int): String {
    val base = site.baseUrl.trimEnd('/')
    val q = URLEncoder.encode(query.trim(), "UTF-8")
    val safePage = page.coerceAtLeast(1)
    return when (site.siteKey.lowercase()) {
      "animster" -> "$base/archive/search-advance?search=$q&page=$safePage"
      "animex" -> {
        if (safePage <= 1) "$base/?s=$q&post_type=anime"
        else "$base/page/$safePage/?s=$q&post_type=anime"
      }
      "anime_ninja" -> "$base/api/search?q=$q"
      "hexdl" -> "$base/wp-json/wp/v2/posts?search=$q&per_page=20&page=$safePage&_embed"
      "zardfilm" -> "$base/wp-json/wp/v2/posts?categories=46675,48&search=$q&per_page=20&page=$safePage&_embed"
      else -> {
        if (site.searchPattern.isNotBlank()) {
          site.searchPattern
            .replace("{base}", base)
            .replace("{query}", q)
            .replace("{page}", safePage.toString())
        } else {
          if (safePage <= 1) "$base/?s=$q" else "$base/page/$safePage/?s=$q"
        }
      }
    }
  }

  private val DOUBLE_SLASH_RE = Regex("^(https?://[^/]+)/{2,}")
  private val NINJA_MEDIA_RE = Regex(
    """/media/(?:p|t|r/\d+|v/\d+)/([A-Za-z0-9_-]{12,})\.(?:webp|jpe?g|png)""",
    RegexOption.IGNORE_CASE,
  )

  private val PHOTON_CDN_HOSTS = setOf(
    "s4.anilist.co",
    "s3.anilist.co",
    "s2.anilist.co",
    "s1.anilist.co",
    "vod.ninjaotaku.com",
    "vod2.anime-ninja.org",
    "vod.anime-ninja.com",
  )

  private val PHOTON_SHARD_RE = Regex(
    """^https?://i([0-3])\.wp\.com/(.+)$""",
    RegexOption.IGNORE_CASE,
  )
  private val SCHEME_PREFIX_RE = Regex("^https?://", RegexOption.IGNORE_CASE)
  private val HOST_RE = Regex("""^https?://([^/:?#]+)""", RegexOption.IGNORE_CASE)
  private val URL_QUERY_PARAM_RE = Regex("""[?&]url=([^&#]+)""", RegexOption.IGNORE_CASE)
  private val WHITESPACE_RE = Regex("\\s+")
  private val ANIMENUB_MANGA_START_RE = Regex("""^/(?:manga|manhwa|manhua|comic|comics|novel|webtoon)(?:/|$)""", RegexOption.IGNORE_CASE)
  private val ANIMENUB_MANGA_ANY_RE = Regex("""/(?:manga|manhwa|manhua|comic|comics|novel|webtoon)/""", RegexOption.IGNORE_CASE)
  private val HEXDL_REDIRECT_H3X_RE = Regex("""^https?://(?:www\.)?h3x\.ir/g/[sd]/""", RegexOption.IGNORE_CASE)
  private val HEXDL_REDIRECT_GAPFILM_RE = Regex("""^https?://(?:[a-z0-9-]+\.)?gapfilm\.ir/(?:download|stream)/""", RegexOption.IGNORE_CASE)
  private val HEXDL_DIRECT_HOST_RE = Regex("""^https?://(?:[a-z0-9-]+\.)?(?:hxdl\.ir|h3x\.ir|hexdl\.com|hexdownload\.[a-z]+|upera\.tv)/""", RegexOption.IGNORE_CASE)
  private val ALLOWED_VIDEO_EXTS = setOf("mp4", "mkv", "avi", "mov", "webm", "m4v", "zip", "rar", "srt", "vtt")

  fun fixDoubleSlash(raw: String): String {
    val t = raw.trim()
    return DOUBLE_SLASH_RE.replace(t, "$1/")
  }

  fun resolveUrl(baseUrl: String, raw: String?): String {
    val cleaned = raw?.trim().orEmpty()
    if (cleaned.isEmpty() || cleaned.startsWith("data:") || cleaned.startsWith("javascript:") || cleaned.startsWith("#")) {
      return ""
    }
    return when {
      cleaned.startsWith("//") -> fixDoubleSlash("https:$cleaned")
      cleaned.startsWith("http://") || cleaned.startsWith("https://") -> fixDoubleSlash(cleaned)
      cleaned.startsWith("/") -> fixDoubleSlash(baseUrl.trimEnd('/') + cleaned)
      else -> fixDoubleSlash(baseUrl.trimEnd('/') + "/" + cleaned)
    }
  }

  fun wrapPhotonImageUrl(rawUrl: String, width: Int = 480, shard: Int = 0): String {
    val clean = fixDoubleSlash(rawUrl.trim())
    if (clean.isBlank()) return ""
    if (clean.contains(".wp.com/", ignoreCase = true)) return clean
    val host = extractHost(clean) ?: return clean
    if (host !in PHOTON_CDN_HOSTS) return clean
    val stripped = clean.replace(SCHEME_PREFIX_RE, "")
    val sep = if (stripped.contains("?")) "&" else "?"
    val safeShard = shard.coerceIn(0, 3)
    return "https://i${safeShard}.wp.com/${stripped}${sep}w=${width}&ssl=1"
  }

  private fun extractHost(url: String): String? {
    val m = HOST_RE.find(url.trim())
    return m?.groupValues?.get(1)?.lowercase()
  }

  private fun stripPhotonQueryParams(rawUrl: String): String {
    val qIdx = rawUrl.indexOf('?')
    if (qIdx < 0) return rawUrl
    val basePart = rawUrl.substring(0, qIdx)
    val queryPart = rawUrl.substring(qIdx + 1)
    val kept = queryPart.split('&').filter { param ->
      val key = param.substringBefore('=').lowercase()
      key != "w" && key != "ssl" && param.isNotBlank()
    }
    return if (kept.isEmpty()) basePart else "$basePart?${kept.joinToString("&")}"
  }

  fun decodeAnimeNinjaRawOrigin(rawUrl: String): String? {
    val clean = fixDoubleSlash(rawUrl.trim())
    val m = NINJA_MEDIA_RE.find(clean) ?: return null
    val decoded = runCatching {
      String(Base64.decode(m.groupValues[1], Base64.URL_SAFE or Base64.NO_WRAP))
    }.getOrNull()
    return decoded?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
      ?.let { fixDoubleSlash(it) }
  }

  fun decodeAnimeNinjaPoster(rawUrl: String, width: Int = 480): String {
    val clean = fixDoubleSlash(rawUrl.trim())
    val m = NINJA_MEDIA_RE.find(clean)
    if (m != null) {
      val decoded = runCatching {
        String(Base64.decode(m.groupValues[1], Base64.URL_SAFE or Base64.NO_WRAP))
      }.getOrNull()
      if (!decoded.isNullOrBlank() && (decoded.startsWith("http://") || decoded.startsWith("https://"))) {
        return wrapPhotonImageUrl(decoded, width = width, shard = 0)
      }
    }
    return wrapPhotonImageUrl(clean, width = width, shard = 0)
  }

  fun posterFallbackChain(url: String, width: Int = 480): List<String> {
    val clean = fixDoubleSlash(url.trim())
    if (clean.isBlank()) return emptyList()

    // Anime-Ninja Iranian proxy (/media/...) loads fastest & without VPN in Iran;
    // keep it FIRST, then Photon shards (for VPN / outages), then raw origin.
    if (clean.contains("anime-ninja", ignoreCase = true) && clean.contains("/media/", ignoreCase = true)) {
      val origin = decodeAnimeNinjaRawOrigin(clean)
      if (!origin.isNullOrBlank()) {
        return linkedSetOf(
          clean,
          wrapPhotonImageUrl(origin, width = width, shard = 0),
          wrapPhotonImageUrl(origin, width = width, shard = 1),
          wrapPhotonImageUrl(origin, width = width, shard = 2),
          origin,
        ).toList()
      }
      return listOf(clean)
    }

    val photonMatch = PHOTON_SHARD_RE.find(clean)
    if (photonMatch != null) {
      val remainder = photonMatch.groupValues[2]
      val originUrl = "https://${stripPhotonQueryParams(remainder)}"
      return linkedSetOf(
        "https://i0.wp.com/$remainder",
        "https://i1.wp.com/$remainder",
        "https://i2.wp.com/$remainder",
        originUrl,
      ).toList()
    }
    val host = extractHost(clean)
    if (host != null && host in PHOTON_CDN_HOSTS) {
      return linkedSetOf(
        wrapPhotonImageUrl(clean, width = width, shard = 0),
        wrapPhotonImageUrl(clean, width = width, shard = 1),
        wrapPhotonImageUrl(clean, width = width, shard = 2),
        clean,
      ).toList()
    }
    return listOf(clean)
  }

  fun unwrapAnimexRedirect(rawUrl: String): String {
    if (!rawUrl.contains("animexstream.top/api/redirect", ignoreCase = true) &&
      !rawUrl.contains("/api/redirect?url=", ignoreCase = true)
    ) {
      return fixDoubleSlash(decodeHtmlEntitiesInUrl(rawUrl))
    }
    return runCatching {
      val cleanRaw = decodeHtmlEntitiesInUrl(rawUrl)
      val target = Uri.parse(cleanRaw).getQueryParameter("url")
        ?: URL_QUERY_PARAM_RE.find(cleanRaw)?.groupValues?.get(1)
      if (!target.isNullOrBlank()) {
        var decoded = runCatching { URLDecoder.decode(target, "UTF-8") }.getOrDefault(target)
        repeat(2) {
          if (decoded.contains("%25", ignoreCase = true) || decoded.contains("%2f", ignoreCase = true) || decoded.contains("%3a", ignoreCase = true)) {
            val next = runCatching { URLDecoder.decode(decoded, "UTF-8") }.getOrDefault(decoded)
            if (next == decoded) return@repeat
            decoded = next
          }
        }
        fixDoubleSlash(decodeHtmlEntitiesInUrl(decoded))
      } else {
        fixDoubleSlash(cleanRaw)
      }
    }.getOrDefault(fixDoubleSlash(decodeHtmlEntitiesInUrl(rawUrl)))
  }

  fun canonicalAnimexKey(rawUrl: String): String {
    var dec = unwrapAnimexRedirect(rawUrl).trim()
    if (dec.isBlank()) return ""
    repeat(3) {
      val next = runCatching { URLDecoder.decode(dec.replace("+", " "), "UTF-8") }.getOrDefault(dec)
      if (next == dec) return@repeat
      dec = next
    }
    return dec.replace(WHITESPACE_RE, " ").trimEnd('/').trim().lowercase()
  }

  fun decodeHtmlEntitiesInUrl(rawUrl: String): String {
    return rawUrl.trim()
      .replace("&#038;", "&", ignoreCase = true)
      .replace("&#38;", "&", ignoreCase = true)
      .replace("&amp;", "&", ignoreCase = true)
      .replace("&#x2F;", "/", ignoreCase = true)
      .replace("&#47;", "/", ignoreCase = true)
  }

  fun isBlockedAnimenubUrl(rawUrl: String): Boolean {
    if (rawUrl.isBlank()) return false
    val path = runCatching { Uri.parse(rawUrl).path.orEmpty().lowercase() }.getOrDefault(rawUrl.lowercase())
    return ANIMENUB_MANGA_START_RE.containsMatchIn(path) ||
      ANIMENUB_MANGA_ANY_RE.containsMatchIn(path)
  }

  fun isHexdlGapfilmRedirectUrl(rawUrl: String): Boolean {
    if (rawUrl.isBlank()) return false
    val low = rawUrl.trim().lowercase()
    return HEXDL_REDIRECT_H3X_RE.containsMatchIn(low) ||
      HEXDL_REDIRECT_GAPFILM_RE.containsMatchIn(low)
  }

  fun isHexdlDirectMediaHost(rawUrl: String): Boolean {
    if (rawUrl.isBlank()) return false
    val low = rawUrl.trim().lowercase()
    return HEXDL_DIRECT_HOST_RE.containsMatchIn(low)
  }

  fun safeVideoFileExtension(url: String, fallback: String = "mp4"): String {
    val path = url.substringBefore('#').substringBefore('?')
    val lastSeg = path.substringAfterLast('/', "")
    if (!lastSeg.contains('.')) return fallback
    val ext = lastSeg.substringAfterLast('.', "").lowercase()
    return if (ext in ALLOWED_VIDEO_EXTS) ext else fallback
  }

  fun refererForPoster(posterUrl: String, siteBaseUrl: String): String? {
    val lower = posterUrl.lowercase()
    if (lower.contains("anime-ninja") && lower.contains("/media/")) {
      return "https://watch.anime-ninja.org/"
    }
    if (lower.contains("anilist.co") ||
      lower.contains("anilistcdn") ||
      lower.contains(".wp.com/")
    ) {
      return null
    }
    return siteBaseUrl.trimEnd('/').takeIf { it.isNotBlank() }?.let { "$it/" }
  }

  fun normalizePersianDigits(input: String): String {
    val sb = StringBuilder(input.length)
    for (ch in input) {
      when (ch) {
        in '۰'..'۹' -> sb.append(('0' + (ch - '۰')))
        in '٠'..'٩' -> sb.append(('0' + (ch - '٠')))
        else -> sb.append(ch)
      }
    }
    return sb.toString()
  }

  fun toPersianDigits(num: Int): String {
    val map = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
    return num.toString().map { if (it in '0'..'9') map[it - '0'] else it }.joinToString("")
  }

  private val SEASON_EN_RE = Regex("""(?:^|[^a-z])s(?:eason)?[\s._-]*(\d{1,2})(?:[^0-9]|$)""", RegexOption.IGNORE_CASE)
  private val SEASON_FA_NUM_RE = Regex("""فصل[\s:_-]*(\d{1,2})""")
  private val EP_SE_RE = Regex("""s(\d{1,2})[\s._-]*e(\d{1,3})""", RegexOption.IGNORE_CASE)
  private val EP_EN_RE = Regex("""(?:^|[^a-z])(?:ep(?:isode)?|e)[\s._-]*(\d{1,4})(?:[^0-9]|$)""", RegexOption.IGNORE_CASE)
  private val EP_FA_RE = Regex("""(?:قسمت|اپیزود)[\s:_-]*(\d{1,4})""")
  private val EP_DASH_RE = Regex("""(?:^|[\s._])-\s*0*(\d{1,4})(?:v\d)?(?:\s*[-.\[\(\s]|$)""", RegexOption.IGNORE_CASE)
  private val EP_BEFORE_EXT_RE = Regex("""(?:^|[\s._\[])0*(\d{1,3})(?:v\d)?\.(?:mkv|mp4|avi|webm)\b""", RegexOption.IGNORE_CASE)
  private val IGNORED_EP_NUMBERS = setOf(360, 480, 540, 720, 1080, 2160)
  private val QUALITY_RE = Regex("""\b(2160p|4k|1080p|720p|540p|480p|360p)\b""", RegexOption.IGNORE_CASE)
  private val QUALITY_BRACKET_RE = Regex("""(?:\[|/)(2160|4k|1080|720|540|480|360)(?:p)?(?:\]|/|\s|$|\.)""", RegexOption.IGNORE_CASE)
  private val SIZE_RE = Regex(
    """(\d+(?:[.,٫]\d+)?)\s*(GB|MB|KB|گیگابایت|مگابایت|کیلوبایت|گیگ|مگ)(?:\b|(?=\s|$|[)\]|•\-،]))""",
    RegexOption.IGNORE_CASE,
  )
  private val YEAR_RE = Regex("""\b(19[6-9]\d|20[0-3]\d)\b""")
  private val RATING_RE = Regex("""(\d(?:\.\d)?)\s*/\s*10""")

  fun extractSeason(raw: String, fallback: Int = 1): Int {
    val s = normalizePersianDigits(raw)
    EP_SE_RE.find(s)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..40 }?.let { return it }
    SEASON_FA_NUM_RE.find(s)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..40 }?.let { return it }
    when {
      s.contains("فصل دهم") -> return 10
      s.contains("فصل نهم") -> return 9
      s.contains("فصل هشتم") -> return 8
      s.contains("فصل هفتم") -> return 7
      s.contains("فصل ششم") -> return 6
      s.contains("فصل پنجم") -> return 5
      s.contains("فصل چهارم") -> return 4
      s.contains("فصل سوم") -> return 3
      s.contains("فصل دوم") -> return 2
      s.contains("فصل اول") -> return 1
    }
    SEASON_EN_RE.find(s)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..40 }?.let { return it }
    return fallback
  }

  private fun isValidEpisodeCandidate(n: Int): Boolean {
    return n in 1..2000 && n !in IGNORED_EP_NUMBERS && n !in 1980..2035
  }

  fun extractEpisode(raw: String, fallback: Int = 0): Int {
    val s = normalizePersianDigits(raw)
    EP_SE_RE.find(s)?.groupValues?.get(2)?.toIntOrNull()?.takeIf(::isValidEpisodeCandidate)?.let { return it }
    EP_FA_RE.find(s)?.groupValues?.get(1)?.toIntOrNull()?.takeIf(::isValidEpisodeCandidate)?.let { return it }
    EP_EN_RE.find(s)?.groupValues?.get(1)?.toIntOrNull()?.takeIf(::isValidEpisodeCandidate)?.let { return it }
    EP_DASH_RE.findAll(s)
      .mapNotNull { it.groupValues[1].toIntOrNull() }
      .firstOrNull(::isValidEpisodeCandidate)
      ?.let { return it }
    EP_BEFORE_EXT_RE.findAll(s)
      .mapNotNull { it.groupValues[1].toIntOrNull() }
      .firstOrNull(::isValidEpisodeCandidate)
      ?.let { return it }
    return fallback
  }

  fun extractQuality(raw: String, fallback: String = "HD"): String {
    val s = normalizePersianDigits(raw)
    val direct = QUALITY_RE.find(s)?.groupValues?.get(1)?.lowercase()
    if (direct != null) return if (direct == "4k") "2160p" else direct
    val bracket = QUALITY_BRACKET_RE.find(s)?.groupValues?.get(1)?.lowercase() ?: return fallback
    return when (bracket) {
      "4k", "2160" -> "2160p"
      else -> "${bracket}p"
    }
  }

  fun extractSize(raw: String): String {
    val s = normalizePersianDigits(raw).replace('٫', '.').replace(',', '.')
    val m = SIZE_RE.find(s) ?: return ""
    val num = m.groupValues[1]
    val unit = when (m.groupValues[2].lowercase()) {
      "گیگابایت", "گیگ", "gb" -> "GB"
      "کیلوبایت", "kb" -> "KB"
      else -> "MB"
    }
    return "$num $unit"
  }

  fun extractSubType(raw: String): String = when {
    raw.contains("[DUB]", ignoreCase = true) ||
      raw.contains("دوبله", ignoreCase = true) ||
      raw.contains("farsi", ignoreCase = true) -> "دوبله فارسی"
    raw.contains("[HS]", ignoreCase = true) ||
      raw.contains("hardsub", ignoreCase = true) ||
      raw.contains("چسبیده", ignoreCase = true) -> "زیرنویس چسبیده"
    raw.contains("[SS]", ignoreCase = true) ||
      raw.contains("softsub", ignoreCase = true) ||
      raw.contains("سافت", ignoreCase = true) ||
      raw.contains("زیرنویس", ignoreCase = true) ||
      raw.contains("sub", ignoreCase = true) -> "زیرنویس فارسی"
    else -> ""
  }

  fun titleFromUrlSlug(url: String): String {
    val cleanedPath = url.trim().substringBefore('#').substringBefore('?').trimEnd('/')
    val rawSeg = cleanedPath.substringAfterLast('/').trim()
    if (rawSeg.isBlank()) return ""
    val decoded = runCatching { URLDecoder.decode(rawSeg, "UTF-8") }.getOrDefault(rawSeg)
    if (decoded.equals("anime", true) || decoded.equals("series", true) || decoded.equals("movies", true)) {
      return ""
    }
    val words = decoded.replace(Regex("""[-_]+"""), " ").trim().split(Regex("""\s+"""))
      .filter { it.isNotBlank() }
    if (words.isEmpty()) return ""
    return words.joinToString(" ") { w ->
      w.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase() else ch.toString() }
    }
  }

  fun extractYear(raw: String): String = YEAR_RE.find(normalizePersianDigits(raw))?.groupValues?.get(1).orEmpty()

  fun extractRating(raw: String): String = RATING_RE.find(normalizePersianDigits(raw))?.groupValues?.get(1).orEmpty()

  private val VALID_RATING_NUM_RE = Regex("""^(\d{1,2}(?:\.\d{1,2})?)$""")

  fun cleanValidRating(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    val normalized = normalizePersianDigits(raw).trim()
    if (normalized.equals("null", true) || normalized == "[]" || normalized == "{}") return ""
    val candidate = normalized.substringBefore('/').trim()
    val match = VALID_RATING_NUM_RE.find(candidate)?.groupValues?.get(1) ?: return ""
    val value = match.toDoubleOrNull() ?: return ""
    if (value < 0.1 || value > 10.0) return ""
    return match
  }

  fun seasonLabel(season: Int): String = "فصل ${toPersianDigits(season.coerceAtLeast(1))}"

  fun episodeLabel(episode: Int): String =
    if (episode > 0) "قسمت ${toPersianDigits(episode)}" else "نسخه کامل"

  fun cleanTitle(raw: String): String {
    val unescaped = runCatching { org.jsoup.parser.Parser.unescapeEntities(raw, false) }.getOrDefault(raw)
    var t = unescaped.replace(Regex("\\s+"), " ").trim()
    val stripPrefixes = listOf(
      "دانلود انیمه ",
      "دانلود انمیه ",
      "دانلود سریال انیمه ",
      "دانلود سریال ",
      "دانلود فیلم انیمه ",
      "دانلود فیلم ",
      "تماشای آنلاین انیمه ",
      "تماشای آنلاین ",
      "دانلود ",
    )
    for (p in stripPrefixes) {
      if (t.startsWith(p)) t = t.removePrefix(p).trim()
    }
    val stripPhrases = listOf(
      "بدون سانسور با زیرنویس فارسی چسبیده",
      "با زیرنویس فارسی چسبیده",
      "با زیرنویس فارسی",
      "با دوبله فارسی",
      "بدون سانسور",
      "لینک مستقیم",
      "پخش آنلاین",
    )
    for (p in stripPhrases) {
      t = t.replace(p, "").trim()
    }
    return t.trim('-', '–', '—', '|', '•', ' ').ifBlank { unescaped.trim() }
  }

  fun buildSeasonBuckets(
    downloads: List<AnimeDownloadLink>,
    streams: List<AnimeStreamLink>,
  ): List<AnimeSeasonBucket> {
    if (downloads.isEmpty() && streams.isEmpty()) return emptyList()
    val seasonKeys = (downloads.map { it.season } + streams.map { it.season }).distinct().sorted()
    return seasonKeys.map { s ->
      val sDownloads = downloads.filter { it.season == s }
      val sStreams = streams.filter { it.season == s }
      val epKeys = (sDownloads.map { it.episode } + sStreams.map { it.episode }).distinct().sortedWith(
        compareBy<Int> { if (it <= 0) 0 else 1 }.thenBy { it }
      )
      val epBuckets = epKeys.map { ep ->
        val epDl = sDownloads.filter { it.episode == ep }
        val epSt = sStreams.filter { it.episode == ep }
        val thumb = epSt.firstOrNull { it.thumbnail.isNotBlank() }?.thumbnail.orEmpty()
        AnimeEpisodeBucket(
          episode = ep,
          label = if (ep > 0) "${seasonLabel(s)} — ${episodeLabel(ep)}" else "${seasonLabel(s)} — نسخه کامل / پوشه‌ها",
          thumbnail = thumb,
          downloads = epDl,
          streams = epSt,
        )
      }
      AnimeSeasonBucket(
        season = s,
        label = seasonLabel(s),
        episodes = epBuckets,
      )
    }
  }

  data class AnimeQualityBatchGroup(
    val quality: String,
    val label: String,
    val urls: List<String>,
    val count: Int,
  )

  fun extractQualityGroups(
    detail: com.example.data.model.AnimeDetailResult,
    season: Int,
  ): List<AnimeQualityBatchGroup> {
    val seasonDirectDownloads = detail.downloads
      .filter { !it.isDir && it.season == season && it.url.startsWith("http", true) }
    if (seasonDirectDownloads.isNotEmpty()) {
      val grouped = linkedMapOf<String, MutableList<AnimeDownloadLink>>()
      for (dl in seasonDirectDownloads) {
        val key = dl.quality.trim().ifBlank { "HD" }
        grouped.getOrPut(key) { mutableListOf() }.add(dl)
      }
      return grouped.entries.map { (q, list) ->
        val sortedUrls = list
          .sortedWith(compareBy<AnimeDownloadLink> { if (it.episode <= 0) 0 else 1 }.thenBy { it.episode })
          .map { it.url }
          .distinct()
        AnimeQualityBatchGroup(
          quality = q,
          label = "همه $q (${toPersianDigits(sortedUrls.size)} قسمت)",
          urls = sortedUrls,
          count = sortedUrls.size,
        )
      }.filter { it.urls.isNotEmpty() }
    }

    val seasonStreams = detail.streams
      .filter { it.season == season && it.url.startsWith("http", true) }
      .sortedWith(compareBy<AnimeStreamLink> { if (it.episode <= 0) 0 else 1 }.thenBy { it.episode })
      .map { it.url }
      .distinct()
    return if (seasonStreams.isNotEmpty()) {
      listOf(
        AnimeQualityBatchGroup(
          quality = "all",
          label = "همه قسمت‌ها (${toPersianDigits(seasonStreams.size)} لینک)",
          urls = seasonStreams,
          count = seasonStreams.size,
        )
      )
    } else emptyList()
  }
}
