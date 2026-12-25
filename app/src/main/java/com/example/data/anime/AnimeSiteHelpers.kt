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
    "supernatural" to "ماوراءطبیعی",
    "mystery" to "رازآلود",
    "sci_fi" to "علمی-تخیلی",
    "horror" to "ترسناک",
    "shounen" to "پسرانه",
    "sports" to "ورزشی",
  )

  fun genresForSite(siteKey: String): List<AnimeGenreOption> =
    if (siteKey.equals("anime_ninja", ignoreCase = true)) ANIME_NINJA_COLLECTIONS
    else SHARED_GENRES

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
        if (g == "all") {
          "$base/archive/type/anime?page=$safePage"
        } else {
          "$base/archive/genre/${genreEnSlug(key, g)}?page=$safePage"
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
        if (g == "all") {
          if (safePage <= 1) "$base/" else "$base/page/$safePage/"
        } else {
          val slug = genreEnSlug(key, g)
          if (safePage <= 1) "$base/genre/$slug" else "$base/genre/$slug/page/$safePage/"
        }
      }
      "hexdl", "zardfilm" -> {
        if (g == "all") {
          if (safePage <= 1) "$base/anime/" else "$base/anime/page/$safePage/"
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
      "anime_ninja" -> {
        if (safePage <= 1) "$base/search?q=$q"
        else "$base/search?q=$q&page=$safePage"
      }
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
    """/media/(?:p|r/\d+|v/\d+)/([A-Za-z0-9_-]{12,})\.(?:webp|jpe?g|png)""",
    RegexOption.IGNORE_CASE,
  )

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

  fun decodeAnimeNinjaPoster(rawUrl: String): String {
    val m = NINJA_MEDIA_RE.find(rawUrl) ?: return fixDoubleSlash(rawUrl)
    return runCatching {
      val decoded = String(Base64.decode(m.groupValues[1], Base64.URL_SAFE or Base64.NO_WRAP))
      if (decoded.startsWith("http://") || decoded.startsWith("https://")) fixDoubleSlash(decoded)
      else rawUrl
    }.getOrDefault(rawUrl)
  }

  fun unwrapAnimexRedirect(rawUrl: String): String {
    if (!rawUrl.contains("animexstream.top/api/redirect", ignoreCase = true) &&
      !rawUrl.contains("/api/redirect?url=", ignoreCase = true)
    ) {
      return fixDoubleSlash(rawUrl)
    }
    return runCatching {
      val parsed = Uri.parse(rawUrl)
      val target = parsed.getQueryParameter("url")
      if (!target.isNullOrBlank()) {
        val decoded = runCatching { URLDecoder.decode(target, "UTF-8") }.getOrDefault(target)
        fixDoubleSlash(decoded)
      } else {
        fixDoubleSlash(rawUrl)
      }
    }.getOrDefault(fixDoubleSlash(rawUrl))
  }

  fun refererForPoster(posterUrl: String, siteBaseUrl: String): String? {
    if (posterUrl.contains("anilist.co", ignoreCase = true) ||
      posterUrl.contains("anilistcdn", ignoreCase = true)
    ) {
      return null
    }
    return siteBaseUrl.trimEnd('/') + "/"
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
  private val QUALITY_RE = Regex("""\b(2160p|4k|1080p|720p|540p|480p|360p)\b""", RegexOption.IGNORE_CASE)
  private val SIZE_RE = Regex("""(\d+(?:\.\d+)?)\s*(GB|MB|KB|گیگابایت|مگابایت)""", RegexOption.IGNORE_CASE)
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

  fun extractEpisode(raw: String, fallback: Int = 0): Int {
    val s = normalizePersianDigits(raw)
    EP_SE_RE.find(s)?.groupValues?.get(2)?.toIntOrNull()?.takeIf { it in 1..2000 }?.let { return it }
    EP_FA_RE.find(s)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..2000 }?.let { return it }
    EP_EN_RE.find(s)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..2000 }?.let { return it }
    return fallback
  }

  fun extractQuality(raw: String, fallback: String = "HD"): String {
    val s = normalizePersianDigits(raw)
    val match = QUALITY_RE.find(s)?.groupValues?.get(1)?.lowercase() ?: return fallback
    return if (match == "4k") "2160p" else match
  }

  fun extractSize(raw: String): String {
    val s = normalizePersianDigits(raw)
    val m = SIZE_RE.find(s) ?: return ""
    val num = m.groupValues[1]
    val unit = m.groupValues[2].lowercase().let {
      when (it) {
        "گیگابایت" -> "GB"
        "مگابایت" -> "MB"
        else -> it.uppercase()
      }
    }
    return "$num $unit"
  }

  fun extractSubType(raw: String): String = when {
    raw.contains("دوبله", ignoreCase = true) || raw.contains("farsi", ignoreCase = true) -> "دوبله"
    raw.contains("زیرنویس", ignoreCase = true) || raw.contains("sub", ignoreCase = true) -> "زیرنویس"
    else -> ""
  }

  fun extractYear(raw: String): String = YEAR_RE.find(normalizePersianDigits(raw))?.groupValues?.get(1).orEmpty()

  fun extractRating(raw: String): String = RATING_RE.find(normalizePersianDigits(raw))?.groupValues?.get(1).orEmpty()

  fun seasonLabel(season: Int): String = "فصل ${toPersianDigits(season.coerceAtLeast(1))}"

  fun episodeLabel(episode: Int): String =
    if (episode > 0) "قسمت ${toPersianDigits(episode)}" else "نسخه کامل"

  fun cleanTitle(raw: String): String {
    var t = raw.replace(Regex("\\s+"), " ").trim()
    val stripPrefixes = listOf(
      "دانلود انیمه ",
      "دانلود سریال انیمه ",
      "دانلود سریال ",
      "دانلود فیلم انیمه ",
      "دانلود فیلم ",
      "تماشای آنلاین انیمه ",
      "تماشای آنلاین ",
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
    return t.trim('-', '–', '—', '|', '•', ' ').ifBlank { raw.trim() }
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
}
