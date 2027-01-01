package com.example.data.anime

import com.example.data.model.AnimeCardItem
import com.example.data.model.AnimeDetailResult
import com.example.data.model.AnimeDownloadLink
import com.example.data.model.AnimeListResult
import com.example.data.model.AnimeSiteDto
import com.example.data.model.AnimeStreamLink
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.net.URLDecoder
import java.util.Locale

object OnDeviceAnimeParsers {

  private fun cleanJsonStr(obj: JSONObject?, key: String): String {
    if (obj == null || !obj.has(key) || obj.isNull(key)) return ""
    val raw = obj.opt(key) ?: return ""
    if (raw is JSONArray || raw is JSONObject) return ""
    val s = raw.toString().trim()
    return if (s.equals("null", true) || s == "[]" || s == "{}") "" else s
  }

  private fun isGenericSiteDescription(desc: String, title: String): Boolean {
    val d = desc.trim()
    if (d.length < 18) return true
    if (title.isNotBlank() && d.equals(title.trim(), ignoreCase = true)) return true
    if (Regex("""^(?:انیمه\s*نینجا|انیمه\s*ناب|انیمکس|هکس\s*دانلود)\s*[|–—-]\s*تماشای\s*آنلاین""", RegexOption.IGNORE_CASE).containsMatchIn(d)) return true
    if (Regex("""^دانلود\s+(?:انیمه|سریال|فیلم)\s+[^.،!؟]{2,60}$""").matches(d) && d.length < 55) return true
    return false
  }

  private fun extractJsonLdDescription(doc: Document): String {
    var best = ""
    for (script in doc.select("""script[type="application/ld+json"]""")) {
      val raw = script.data().ifBlank { script.html() }.trim()
      if (raw.isBlank()) continue
      fun walk(node: Any?) {
        when (node) {
          is JSONObject -> {
            val d = cleanJsonStr(node, "description")
            if (d.isNotBlank()) {
              val clean = Parser.unescapeEntities(Jsoup.parse(d).text(), false).trim()
              if (clean.length > best.length) best = clean
            }
            val graph = node.optJSONArray("@graph")
            if (graph != null) walk(graph)
          }
          is JSONArray -> {
            for (i in 0 until node.length()) walk(node.opt(i))
          }
        }
      }
      runCatching {
        if (raw.startsWith("[")) walk(JSONArray(raw))
        else if (raw.startsWith("{")) walk(JSONObject(raw))
      }
    }
    return best
  }

  private fun extractJsonLdGenres(doc: Document): List<String> {
    val out = linkedSetOf<String>()
    for (script in doc.select("""script[type="application/ld+json"]""")) {
      val raw = script.data().ifBlank { script.html() }.trim()
      if (raw.isBlank()) continue
      fun walk(node: Any?) {
        when (node) {
          is JSONObject -> {
            val g = node.opt("genre")
            when (g) {
              is JSONArray -> {
                for (i in 0 until g.length()) {
                  val s = g.optString(i).trim()
                  if (s.length in 2..28 && !s.equals("null", true)) out.add(s)
                }
              }
              is String -> {
                g.split(',', '،').map { it.trim() }.filter { it.length in 2..28 && !it.equals("null", true) }.forEach { out.add(it) }
              }
            }
            val graph = node.optJSONArray("@graph")
            if (graph != null) walk(graph)
          }
          is JSONArray -> {
            for (i in 0 until node.length()) walk(node.opt(i))
          }
        }
      }
      runCatching {
        if (raw.startsWith("[")) walk(JSONArray(raw))
        else if (raw.startsWith("{")) walk(JSONObject(raw))
      }
    }
    return out.toList().take(10)
  }

  private fun pickBestDescription(candidates: List<String>, title: String): String {
    val normalized = candidates
      .map { it.replace(Regex("\\s+"), " ").trim().trimEnd('…', '.') .let { s -> if (it.trim().endsWith("…")) s else it.replace(Regex("\\s+"), " ").trim() } }
      .filter { it.isNotBlank() && !it.equals("null", true) }
    val nonGeneric = normalized.filterNot { isGenericSiteDescription(it, title) }
    return nonGeneric.maxByOrNull { it.length } ?: normalized.firstOrNull().orEmpty()
  }

  private fun extractAnimsterYear(obj: JSONObject): String {
    val direct = cleanJsonStr(obj, "year")
    if (direct.isNotBlank()) return direct
    val arr = obj.optJSONArray("year")
    if (arr != null && arr.length() > 0) {
      val first = arr.opt(0)
      if (first is JSONObject) {
        return cleanJsonStr(first, "title").ifBlank { cleanJsonStr(first, "name") }
      }
      val s = arr.optString(0).trim()
      if (s.isNotBlank() && !s.equals("null", true)) return s
    }
    return ""
  }

  private fun extractAnimsterRating(obj: JSONObject): String {
    val meta0 = obj.optJSONArray("post_meta")?.optJSONObject(0)
    val candidates = listOf(
      cleanJsonStr(meta0, "mal_rating"),
      cleanJsonStr(meta0, "score"),
      cleanJsonStr(meta0, "imdb_rating"),
      cleanJsonStr(obj, "rate"),
      cleanJsonStr(obj, "imdb"),
    )
    for (c in candidates) {
      val valid = AnimeSiteHelpers.cleanValidRating(c)
      if (valid.isNotBlank()) return valid
    }
    return ""
  }

  private fun decodeQueryParam(url: String, key: String): String {
    val m = Regex("""[?&]$key=([^&#]+)""", RegexOption.IGNORE_CASE).find(url) ?: return ""
    val raw = m.groupValues[1].replace("+", " ")
    return runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw).trim()
  }

  private fun extractCodecAndReleaseTags(text: String): List<String> {
    val tags = mutableListOf<String>()
    if (text.contains("x265", true) || text.contains("hevc", true)) tags.add("x265")
    if (text.contains("10bit", true) || text.contains("10-bit", true)) tags.add("10bit")
    if (text.contains("bluray", true) || text.contains("bdrip", true)) tags.add("BluRay")
    else if (text.contains("web-dl", true) || text.contains("webrip", true)) tags.add("WEB-DL")
    if (text.contains("دوبله", true) || text.contains("dub", true) || text.contains("farsi", true)) tags.add("دوبله فارسی")
    else if (text.contains("چسبیده", true) || text.contains("hardsub", true)) tags.add("زیرنویس چسبیده")
    else if (text.contains("softsub", true) || text.contains("سافت", true)) tags.add("سافت‌ساب")
    else if (text.contains("زیرنویس", true) || text.contains("sub", true)) tags.add("زیرنویس فارسی")
    return tags.distinct()
  }

  private val VIDEO_EXT_RE = Regex("""\.(?:mkv|mp4|webm|mov|m3u8)(?:\?|$)""", RegexOption.IGNORE_CASE)
  private val M3U8_IN_HTML_RE = Regex("""https?://[^"'\\s<>]+\.m3u8[^"'\\s<>]*""", RegexOption.IGNORE_CASE)
  private val MP4_IN_HTML_RE = Regex("""https?://[^"'\\s<>]+\.(?:mp4|mkv)(?:\?[^"'\\s<>]*)?""", RegexOption.IGNORE_CASE)
  private val HEXDL_DOWNLOAD_HOST_RE = Regex(
    """/dl/|/download/|dl\.hexdl|s\d+\.hexdl|hxdl\.ir|h3x\.ir|hexdownload\.|upera\.tv""",
    RegexOption.IGNORE_CASE,
  )
  private val RES_1080_720_480_RE = Regex("""(?:1080|720|480)""")
  private val PLAYONLINE_ID_RE = Regex("""playonline\?id=(\d+)""", RegexOption.IGNORE_CASE)
  private val PARAM_ROW_RE = Regex("""[?&]row=""", RegexOption.IGNORE_CASE)
  private val PARAM_EP_RE = Regex("""[?&]ep=(\d+)""", RegexOption.IGNORE_CASE)
  private val PARAM_SEASON_RE = Regex("""[?&]season=(\d+)""")

  private fun extractLazyImgSrc(img: Element?, baseUrl: String): String {
    if (img == null) return ""
    val candidates = listOf(
      img.attr("data-lazy-src"),
      img.attr("data-src"),
      img.attr("data-original"),
      img.attr("src"),
    )
    for (c in candidates) {
      val trimmed = c.trim()
      if (trimmed.isBlank() || trimmed.startsWith("data:", ignoreCase = true)) continue
      val resolved = AnimeSiteHelpers.resolveUrl(baseUrl, trimmed)
      if (resolved.isNotBlank()) return resolved
    }
    return ""
  }

  private fun isJsonPayload(raw: String): Boolean {
    val t = raw.trimStart()
    return t.startsWith("{") || t.startsWith("[")
  }

  private fun isInsideExcludedPosterContainer(el: Element): Boolean {
    var cur: Element? = el
    while (cur != null) {
      val tag = cur.tagName().lowercase()
      if (tag == "header" || tag == "nav" || tag == "footer" || tag == "aside") return true
      val cls = cur.className().lowercase()
      val id = cur.id().lowercase()
      if (cls.contains("sidebar") || cls.contains("related") || cls.contains("similar") || cls.contains("comments") ||
        cls.contains("slider") || cls.contains("carousel") || cls.contains("swiper") || cls.contains("owl-carousel") ||
        cls.contains("widget") ||
        id.contains("sidebar") || id.contains("related") || id.contains("comments") ||
        id.contains("slider") || id.contains("carousel")
      ) {
        return true
      }
      cur = cur.parent()
    }
    return false
  }

  private val SITE_TITLE_SUFFIX_RE = Regex(
    """\s*[-–—|•]\s*(?:انیمکس|animex|انیمه\s*ناب|animenub|فیلم\s*2\s*مدیا|فیلم2مدیا|film2media|f2mtv|هکس\s*دی\s*ال|hexdl|زردفیلم|zardfilm|انیمه\s*نینجا|anime[- ]?ninja).*$""",
    RegexOption.IGNORE_CASE,
  )

  private fun stripSiteSuffix(raw: String): String {
    return raw.replace(SITE_TITLE_SUFFIX_RE, "").trim()
  }

  internal fun extractSafeDetailTitle(doc: Document, url: String): String {
    val h1 = doc.selectFirst("h1.singletitle, h1.entry-title, h1.post_title, article h1, main h1, h1")
      ?.text()?.trim().orEmpty()
    if (h1.isNotBlank()) {
      val cleaned = AnimeSiteHelpers.cleanTitle(stripSiteSuffix(h1))
      if (cleaned.isNotBlank()) return cleaned
    }
    val ogTitle = doc.selectFirst("""meta[property="og:title"]""")?.attr("content")?.trim().orEmpty()
    if (ogTitle.isNotBlank()) {
      val cleaned = AnimeSiteHelpers.cleanTitle(stripSiteSuffix(ogTitle))
      if (cleaned.isNotBlank()) return cleaned
    }
    val docTitle = doc.title().trim()
    if (docTitle.isNotBlank()) {
      val cleaned = AnimeSiteHelpers.cleanTitle(stripSiteSuffix(docTitle))
      if (cleaned.isNotBlank()) return cleaned
    }
    return AnimeSiteHelpers.cleanTitle(AnimeSiteHelpers.titleFromUrlSlug(url))
  }

  private fun isF2mBotChallengeHtml(html: String): Boolean {
    if (html.length >= 40_000) return false
    return html.contains("id=\"anubis_challenge\"", ignoreCase = true) ||
      html.contains("id='anubis_challenge'", ignoreCase = true) ||
      html.contains("anubis-main", ignoreCase = true) ||
      html.contains("cf-browser-verification", ignoreCase = true) ||
      html.contains("<title>Just a moment...</title>", ignoreCase = true)
  }

  internal fun isBotChallengeNotice(notice: String?): Boolean {
    return !notice.isNullOrBlank() && notice.contains("چالش امنیتی")
  }

  fun parseList(site: AnimeSiteDto, html: String, page: Int, isSearch: Boolean): AnimeListResult {
    val key = site.siteKey.lowercase()
    val result = when (key) {
      "anime_ninja" -> {
        if (isJsonPayload(html)) parseAnimeNinjaSearchJson(site, html, page)
        else parseAnimeNinjaList(site, html, page)
      }
      "animster" -> parseAnimsterList(site, html, page)
      "f2mtv" -> parseF2mtvList(site, html, page)
      "animex" -> parseAnimexList(site, html, page, isSearch)
      "hexdl" -> {
        if (isJsonPayload(html)) parseWpJsonList(site, html, page)
        else parseGenericWpList(site, html, page, isSearch, preferPathSegment = null)
      }
      "zardfilm" -> {
        if (isJsonPayload(html)) parseWpJsonList(site, html, page)
        else parseGenericWpList(site, html, page, isSearch, preferPathSegment = null)
      }
      "animenub" -> parseGenericWpList(site, html, page, isSearch, preferPathSegment = null)
      else -> parseGenericWpList(site, html, page, isSearch, preferPathSegment = null)
    }
    return if (key == "animenub") {
      result.copy(items = result.items.filterNot { AnimeSiteHelpers.isBlockedAnimenubUrl(it.url) })
    } else {
      result
    }
  }

  fun parseDetail(site: AnimeSiteDto, url: String, html: String): AnimeDetailResult {
    return when (site.siteKey.lowercase()) {
      "anime_ninja" -> parseAnimeNinjaDetail(site, url, html)
      "animster" -> parseAnimsterDetail(site, url, html)
      "animex" -> parseAnimexDetail(site, url, html)
      "f2mtv" -> parseF2mtvDetail(site, url, html)
      "hexdl" -> parseHexdlDetail(site, url, html)
      "zardfilm" -> parseZardfilmDetail(site, url, html)
      "animenub" -> parseAnimenubDetail(site, url, html)
      else -> parseZardfilmDetail(site, url, html)
    }
  }

  // ==================== 1) Anime-Ninja ====================

  private val NINJA_WATCH_SERIES_RE = Regex("""/watch/([^/?#]+)/([^/?#]+)(?:/(\d+))?""")

  internal fun parseAnimeNinjaSearchJson(site: AnimeSiteDto, jsonText: String, page: Int = 1): AnimeListResult {
    val base = site.baseUrl.trimEnd('/')
    val items = mutableListOf<AnimeCardItem>()
    val seen = LinkedHashSet<String>()
    val trimmed = jsonText.trim()
    val dataArr: JSONArray? = runCatching {
      if (trimmed.startsWith("[")) {
        JSONArray(trimmed)
      } else {
        val obj = JSONObject(trimmed)
        obj.optJSONArray("data") ?: obj.optJSONArray("items") ?: obj.optJSONArray("results")
      }
    }.getOrNull()

    if (dataArr != null) {
      for (i in 0 until dataArr.length()) {
        val obj = dataArr.optJSONObject(i) ?: continue
        val publicId = cleanJsonStr(obj, "public_id").ifBlank { cleanJsonStr(obj, "id") }
        val enSlug = cleanJsonStr(obj, "en_slug").ifBlank { cleanJsonStr(obj, "slug") }
        val titleRaw = cleanJsonStr(obj, "title")
          .ifBlank { cleanJsonStr(obj, "en_title") }
          .ifBlank { cleanJsonStr(obj, "name") }
        if (publicId.isBlank() || enSlug.isBlank() || titleRaw.length < 2) continue
        val seriesUrl = "$base/watch/$publicId/$enSlug"
        if (!seen.add(seriesUrl)) continue
        val cover = cleanJsonStr(obj, "cover_image").ifBlank { cleanJsonStr(obj, "poster") }
        val poster = if (cover.isNotBlank()) AnimeSiteHelpers.resolveUrl(base, cover) else ""
        val format = cleanJsonStr(obj, "format")
        val episodesInt = obj.optInt("episodes", 0)
        val badge = when {
          format.equals("MOVIE", ignoreCase = true) -> "سینمایی"
          episodesInt > 0 -> "${AnimeSiteHelpers.toPersianDigits(episodesInt)} قسمت"
          else -> ""
        }
        val year = cleanJsonStr(obj, "year").ifBlank { cleanJsonStr(obj, "season_year") }
        val rating = AnimeSiteHelpers.cleanValidRating(
          cleanJsonStr(obj, "rating").ifBlank { cleanJsonStr(obj, "score") }
        )
        items.add(
          AnimeCardItem(
            siteKey = site.siteKey,
            siteName = site.name,
            title = AnimeSiteHelpers.cleanTitle(titleRaw),
            url = seriesUrl,
            poster = poster,
            year = AnimeSiteHelpers.extractYear(year),
            rating = rating,
            badge = badge,
          )
        )
      }
    }
    return AnimeListResult(items = items, page = page, hasNext = false)
  }

  private fun parseAnimeNinjaList(site: AnimeSiteDto, html: String, page: Int): AnimeListResult {
    val doc = Jsoup.parse(html, site.baseUrl)
    val base = site.baseUrl.trimEnd('/')
    val items = mutableListOf<AnimeCardItem>()
    val seen = LinkedHashSet<String>()

    for (a in doc.select("""a[href*="/watch/"]""")) {
      val absHref = AnimeSiteHelpers.resolveUrl(base, a.attr("href"))
      val m = NINJA_WATCH_SERIES_RE.find(absHref) ?: continue
      val code = m.groupValues[1]
      val slug = m.groupValues[2]
      val epNum = m.groupValues[3]
      val seriesUrl = "$base/watch/$code/$slug"
      if (!seen.add(seriesUrl)) continue

      // Shared-parent guard: strictly scope poster and title extraction to `a` itself
      // so wrapper containers holding multiple /watch/{code}/{slug} links never mix posters.
      val img = a.selectFirst("img")
      val poster = extractLazyImgSrc(img, base)

      val title = a.selectFirst("h2, h3, h4, .title, [class*=title]")?.text()?.trim()
        ?.ifBlank { null }
        ?: img?.attr("alt")?.trim()?.ifBlank { null }
        ?: a.attr("title").trim().ifBlank { null }
        ?: a.text().trim()
      if (title.length < 2) continue

      val cardText = a.text()
      val badge = if (epNum.isNotBlank()) "قسمت ${AnimeSiteHelpers.toPersianDigits(epNum.toIntOrNull() ?: 0)}" else ""
      items.add(
        AnimeCardItem(
          siteKey = site.siteKey,
          siteName = site.name,
          title = AnimeSiteHelpers.cleanTitle(title),
          url = seriesUrl,
          poster = poster,
          year = AnimeSiteHelpers.extractYear(cardText),
          rating = AnimeSiteHelpers.cleanValidRating(AnimeSiteHelpers.extractRating(cardText)),
          badge = badge,
        )
      )
    }

    val hasNext = doc.selectFirst("""a[rel=next], a[href*="page=${page + 1}"]""") != null || items.size >= 12
    return AnimeListResult(items = items, page = page, hasNext = hasNext)
  }

  private fun parseAnimeNinjaDetail(site: AnimeSiteDto, url: String, html: String): AnimeDetailResult {
    val doc = Jsoup.parse(html, url)
    val base = site.baseUrl.trimEnd('/')
    val mSeries = NINJA_WATCH_SERIES_RE.find(url)
    val code = mSeries?.groupValues?.get(1).orEmpty()
    val slug = mSeries?.groupValues?.get(2).orEmpty()

    val title = extractSafeDetailTitle(doc, url)
    val rawOgPoster = doc.selectFirst("""meta[property="og:image"]""")?.attr("content")?.trim().orEmpty()
    val poster = if (rawOgPoster.isNotBlank()) {
      AnimeSiteHelpers.resolveUrl(base, rawOgPoster)
    } else ""
    val metaDesc = doc.selectFirst("""meta[name="description"], meta[property="og:description"]""")?.attr("content")?.trim().orEmpty()
    val desc = if (!isGenericSiteDescription(metaDesc, title)) {
      metaDesc
    } else {
      doc.select(".arc-panel article p, article p, [class*=synopsis], [class*=description], main p")
        .map { it.text().trim() }
        .filter { it.length >= 25 && !isGenericSiteDescription(it, title) }
        .distinct()
        .take(3)
        .joinToString("\n")
        .ifBlank { metaDesc }
    }
    val ninjaSkipGenres = setOf("ترند", "ترند شده", "تازه‌ها", "معروف", "معروف‌ها", "قسمت جدید", "صفحه اصلی", "انیمه", "سریال", "سینمایی", "ژانرها", "ژانر")
    val genres = doc.select(""".arc-genre-list .arc-genre, button.arc-genre, .arc-genre, a[href*="/genre/"]""")
      .filter { it.closest("header, nav, footer") == null }
      .map { it.text().trim() }
      .filter { it.length in 2..28 && it !in ninjaSkipGenres }
      .distinct()
      .take(10)

    val streams = mutableListOf<AnimeStreamLink>()
    val seenStream = HashSet<String>()

    // Direct m3u8 / mp4 embedded in page scripts
    M3U8_IN_HTML_RE.findAll(html).forEach { m ->
      val m3u = m.value.replace("\\/", "/")
      if (seenStream.add(m3u)) {
        streams.add(
          AnimeStreamLink(
            label = "پخش مستقیم HLS (پلیر داخلی)",
            quality = "HLS",
            season = 1,
            seasonLabel = "فصل ۱",
            episode = 0,
            episodeLabel = "نسخه کامل",
            thumbnail = poster,
            url = m3u,
            playerType = "video",
          )
        )
      }
    }

    // Episode links: /watch/{code}/{slug}/{ep}
    val epPrefix = if (code.isNotBlank() && slug.isNotBlank()) "/watch/$code/$slug/" else "/watch/"
    for (a in doc.select("""a[href*="$epPrefix"]""")) {
      val href = AnimeSiteHelpers.resolveUrl(base, a.attr("href"))
      val m = NINJA_WATCH_SERIES_RE.find(href) ?: continue
      val epNum = m.groupValues[3].toIntOrNull() ?: continue
      if (!seenStream.add(href)) continue

      val img = a.selectFirst("img")
      val rawThumb = img?.attr("data-src")?.ifBlank { null }
        ?: img?.attr("data-lazy-src")?.ifBlank { null }
        ?: img?.attr("src").orEmpty()
      val thumb = if (rawThumb.isNotBlank()) {
        AnimeSiteHelpers.resolveUrl(base, rawThumb)
      } else poster

      val text = a.text()
      val isVip = a.outerHtml().contains("vip-subscription", ignoreCase = true) ||
        text.contains("ویژه", ignoreCase = true)
      streams.add(
        AnimeStreamLink(
          label = "پخش آنلاین فصل ۱ • قسمت ${AnimeSiteHelpers.toPersianDigits(epNum)}" + if (isVip) " (VIP)" else "",
          quality = if (isVip) "VIP" else "VOD",
          season = 1,
          seasonLabel = "فصل ۱",
          episode = epNum,
          episodeLabel = AnimeSiteHelpers.episodeLabel(epNum),
          thumbnail = thumb,
          url = href,
          playerType = "anime_ninja_vod",
          isVip = isVip,
        )
      )
    }

    val groups = mutableListOf<Pair<String, String>>()
    val seenGroup = HashSet<String>()
    for (a in doc.select("""a[href*="episode_group="]""")) {
      val href = AnimeSiteHelpers.resolveUrl(base, a.attr("href"))
      val label = a.text().trim().ifBlank { "گروه قسمت‌ها" }
      if (href.isNotBlank() && seenGroup.add(href)) {
        groups.add(label to href)
      }
    }

    val sortedStreams = streams.sortedWith(compareBy<AnimeStreamLink> { it.episode })
    val seasons = AnimeSiteHelpers.buildSeasonBuckets(emptyList(), sortedStreams)
    val notice = "روی Anime-Ninja، پخش قسمت‌ها به‌صورت مستقیم (HLS + زیرنویس فارسی) در پلیر داخلی اجرا می‌شود و در صورت نیاز به‌طور خودکار در WebView باز خواهد شد."

    return AnimeDetailResult(
      siteKey = site.siteKey,
      siteName = site.name,
      url = url,
      title = AnimeSiteHelpers.cleanTitle(title),
      poster = poster,
      description = desc,
      year = AnimeSiteHelpers.extractYear(title),
      genres = genres,
      streams = sortedStreams,
      seasons = seasons,
      episodeGroups = groups,
      notice = notice,
    )
  }

  // ==================== 2) Animster (Inertia.js data-page JSON) ====================

  private fun extractInertiaDataPage(html: String): JSONObject? {
    val doc = Jsoup.parse(html)
    val appEl = doc.selectFirst("#app[data-page]") ?: return null
    val rawJson = appEl.attr("data-page")
    if (rawJson.isBlank()) return null
    return runCatching { JSONObject(rawJson) }.getOrNull()
  }

  private fun parseAnimsterList(site: AnimeSiteDto, html: String, page: Int): AnimeListResult {
    val dataPage = extractInertiaDataPage(html)
    val base = site.baseUrl.trimEnd('/')
    if (dataPage != null) {
      val postsObj = dataPage.optJSONObject("props")?.optJSONObject("posts")
      val dataArr = postsObj?.optJSONArray("data")
      if (dataArr != null) {
        val parsedPairs = mutableListOf<Pair<Boolean, AnimeCardItem>>()
        for (i in 0 until dataArr.length()) {
          val obj = dataArr.optJSONObject(i) ?: continue
          val slug = obj.optString("slug").trim()
          val title = obj.optString("title").ifBlank { obj.optString("name") }.trim()
          val rawPostUrl = obj.optString("post_url").trim()
          if (slug.isBlank() && rawPostUrl.isBlank() && title.isBlank()) continue

          val postType = obj.optString("type").ifBlank { obj.optString("post_type") }.lowercase()
          val isMovie = postType.contains("movie") || rawPostUrl.contains("anime-movie", ignoreCase = true)
          val detailUrl = when {
            rawPostUrl.isNotBlank() -> AnimeSiteHelpers.resolveUrl(base, rawPostUrl)
            slug.isNotBlank() && isMovie -> "$base/anime-movie/$slug"
            slug.isNotBlank() -> "$base/anime/$slug"
            else -> base
          }

          val rawImg = cleanJsonStr(obj, "image").ifBlank { cleanJsonStr(obj, "poster") }
          val poster = AnimeSiteHelpers.resolveUrl(base, rawImg)
          val year = extractAnimsterYear(obj)
          val yearInt = AnimeSiteHelpers.normalizePersianDigits(year).toIntOrNull() ?: 0
          val rating = extractAnimsterRating(obj)
          val isVip = obj.optBoolean("vip", false) || obj.optInt("vip", 0) == 1

          val malStatus = cleanJsonStr(obj.optJSONArray("post_meta")?.optJSONObject(0), "mal_status")
          val isUpcoming = malStatus.contains("not yet aired", ignoreCase = true) || yearInt >= 2027

          val genresArr = obj.optJSONArray("genres")
          val genres = mutableListOf<String>()
          if (genresArr != null) {
            for (gIdx in 0 until genresArr.length()) {
              val gObj = genresArr.optJSONObject(gIdx)
              val gName = gObj?.optString("title")?.ifBlank { gObj.optString("name") }
                ?: genresArr.optString(gIdx)
              if (gName.isNotBlank()) genres.add(gName.trim())
            }
          }

          val badge = when {
            isUpcoming && yearInt > 0 -> "🔜 اکران $year"
            isUpcoming -> "🔜 به‌زودی"
            isVip -> "VIP"
            else -> ""
          }
          parsedPairs.add(
            isUpcoming to AnimeCardItem(
              siteKey = site.siteKey,
              siteName = site.name,
              title = AnimeSiteHelpers.cleanTitle(title),
              url = detailUrl,
              poster = poster,
              year = year,
              rating = rating,
              badge = badge,
              genres = genres.take(4),
            )
          )
        }
        // Stable sort: aired/available items first, upcoming ("Not yet aired" / 2027+) last
        val sortedItems = parsedPairs
          .sortedBy { if (it.first) 1 else 0 }
          .map { it.second }
        val lastPage = postsObj.optInt("last_page", 1)
        val hasNext = page < lastPage || postsObj.optString("next_page_url").isNotBlank()
        return AnimeListResult(items = sortedItems, page = page, hasNext = hasNext)
      }
    }
    return parseGenericWpList(site, html, page, isSearch = false, preferPathSegment = "/anime/")
  }

  private fun parseAnimsterDetail(site: AnimeSiteDto, url: String, html: String): AnimeDetailResult {
    val base = site.baseUrl.trimEnd('/')
    val dataPage = extractInertiaDataPage(html)
    val post = dataPage?.optJSONObject("props")?.optJSONObject("posts")
      ?: return parseZardfilmDetail(site, url, html)

    val slug = post.optString("slug").trim()
    val title = post.optString("title").ifBlank { post.optString("name") }.trim()
    val poster = AnimeSiteHelpers.resolveUrl(base, cleanJsonStr(post, "image").ifBlank { cleanJsonStr(post, "poster") })
    val rawDesc = cleanJsonStr(post, "summery")
      .ifBlank { cleanJsonStr(post, "description") }
      .ifBlank { cleanJsonStr(post, "en_summery") }
    val desc = if (rawDesc.isNotBlank()) Jsoup.parse(rawDesc).text().trim() else ""
    val year = extractAnimsterYear(post)
    val rating = extractAnimsterRating(post)

    val genres = mutableListOf<String>()
    val gArr = post.optJSONArray("genres")
    if (gArr != null) {
      for (i in 0 until gArr.length()) {
        val gObj = gArr.optJSONObject(i)
        val gn = gObj?.optString("title")?.ifBlank { gObj.optString("name") } ?: gArr.optString(i)
        if (gn.isNotBlank()) genres.add(gn.trim())
      }
    }

    val downloads = mutableListOf<AnimeDownloadLink>()
    val streams = mutableListOf<AnimeStreamLink>()
    val seenDl = HashSet<String>()
    val seenSt = HashSet<String>()

    fun isValidAnimsterMediaUrl(raw: String): Boolean {
      val s = raw.trim()
      if (s.isBlank()) return false
      if (s.equals("null", true) || s.equals("undefined", true) || s.equals("none", true) || s == "#" || s.startsWith("javascript:", true)) return false
      if (s.endsWith("/null", true) || s.endsWith("/null/", true)) return false
      return s.startsWith("http://", true) || s.startsWith("https://", true) || s.startsWith("//") ||
        (s.startsWith("/") && s.length > 5 && VIDEO_EXT_RE.containsMatchIn(s))
    }

    // Series: serial_dl -> [{"season-name": "...", "dl-links": [{ "episode": ..., "quality": [{"quality-name", "serial_size", "quality-dl-link"}] }]}]
    val serialDl = post.optJSONArray("serial_dl")
    if (serialDl != null) {
      for (sIdx in 0 until serialDl.length()) {
        val seasonObj = serialDl.optJSONObject(sIdx) ?: continue
        val seasonNameRaw = cleanJsonStr(seasonObj, "season-name").ifBlank { cleanJsonStr(seasonObj, "season_name") }
        val seasonNum = AnimeSiteHelpers.extractSeason(seasonNameRaw, fallback = sIdx + 1)
        val sLabel = seasonNameRaw.ifBlank { AnimeSiteHelpers.seasonLabel(seasonNum) }
        val dlLinks = seasonObj.optJSONArray("dl-links") ?: seasonObj.optJSONArray("dl_links") ?: continue

        for (eIdx in 0 until dlLinks.length()) {
          val epObj = dlLinks.optJSONObject(eIdx) ?: continue
          val epRaw = cleanJsonStr(epObj, "episode")
          val epNum = AnimeSiteHelpers.extractEpisode("قسمت $epRaw", fallback = epRaw.toIntOrNull() ?: (eIdx + 1))
          val epLabel = AnimeSiteHelpers.episodeLabel(epNum)
          val isFarsi = epObj.optBoolean("farsi", false) || epObj.optInt("farsi", 0) == 1
          val subType = if (isFarsi) "دوبله" else if (cleanJsonStr(epObj, "subtitle").isNotBlank()) "زیرنویس" else ""

          val qArr = epObj.optJSONArray("quality") ?: JSONArray()
          for (qIdx in 0 until qArr.length()) {
            val qObj = qArr.optJSONObject(qIdx) ?: continue
            val rawLink = cleanJsonStr(qObj, "quality-dl-link").ifBlank { cleanJsonStr(qObj, "quality_dl_link") }
            if (!isValidAnimsterMediaUrl(rawLink)) continue
            val fixedLink = AnimeSiteHelpers.fixDoubleSlash(AnimeSiteHelpers.resolveUrl(base, rawLink))
            if (!isValidAnimsterMediaUrl(fixedLink)) continue
            val qName = cleanJsonStr(qObj, "quality-name").ifBlank { AnimeSiteHelpers.extractQuality(fixedLink) }
            val qSize = cleanJsonStr(qObj, "serial_size")
            if (seenDl.add(fixedLink)) {
              downloads.add(
                AnimeDownloadLink(
                  label = "$sLabel • $epLabel ($qName)" + if (subType.isNotBlank()) " — $subType" else "",
                  quality = qName,
                  size = qSize,
                  subType = subType,
                  season = seasonNum,
                  seasonLabel = sLabel,
                  episode = epNum,
                  episodeLabel = epLabel,
                  url = fixedLink,
                )
              )
            }
          }

          val onlineCandidates = listOf(
            "1080p" to cleanJsonStr(epObj, "online_link_1080"),
            "720p" to cleanJsonStr(epObj, "online_link_720"),
            "480p" to cleanJsonStr(epObj, "online_link_480"),
            "HD" to cleanJsonStr(epObj, "online_link_serial"),
          )
          var addedStreamForEp = false
          for ((qLabel, rawOnline) in onlineCandidates) {
            if (!isValidAnimsterMediaUrl(rawOnline)) continue
            val fixed = AnimeSiteHelpers.fixDoubleSlash(AnimeSiteHelpers.resolveUrl(base, rawOnline))
            if (!isValidAnimsterMediaUrl(fixed)) continue
            if (seenSt.add(fixed)) {
              addedStreamForEp = true
              val isDirectVid = VIDEO_EXT_RE.containsMatchIn(fixed)
              streams.add(
                AnimeStreamLink(
                  label = "$sLabel • $epLabel — پخش آنلاین ($qLabel)",
                  quality = qLabel,
                  season = seasonNum,
                  seasonLabel = sLabel,
                  episode = epNum,
                  episodeLabel = epLabel,
                  thumbnail = poster,
                  url = fixed,
                  playerType = if (isDirectVid) "video" else "web",
                )
              )
            }
          }
          if (!addedStreamForEp && slug.isNotBlank()) {
            val watchFallback = "$base/anime/$slug/watch/$seasonNum/$epNum"
            if (seenSt.add(watchFallback)) {
              streams.add(
                AnimeStreamLink(
                  label = "$sLabel • $epLabel — پخش آنلاین",
                  quality = "Web",
                  season = seasonNum,
                  seasonLabel = sLabel,
                  episode = epNum,
                  episodeLabel = epLabel,
                  thumbnail = poster,
                  url = watchFallback,
                  playerType = "web",
                )
              )
            }
          }
        }
      }
    }

    // Movie: film_dl (nested film-dl-link[] OR flat legacy format) & post online_link_*
    val hasSeriesEpisodes = downloads.any { it.episode > 0 } || streams.any { it.episode > 0 }
    val filmDl = post.optJSONArray("film_dl")
    if (filmDl != null) {
      for (i in 0 until filmDl.length()) {
        val fObj = filmDl.optJSONObject(i) ?: continue
        val nestedLinks = fObj.optJSONArray("film-dl-link") ?: fObj.optJSONArray("film_dl_link")
        if (nestedLinks != null) {
          for (j in 0 until nestedLinks.length()) {
            val lObj = nestedLinks.optJSONObject(j) ?: continue
            val rawLink = cleanJsonStr(lObj, "dl-film-link")
              .ifBlank { cleanJsonStr(lObj, "quality-dl-link") }
              .ifBlank { cleanJsonStr(lObj, "link") }
              .ifBlank { cleanJsonStr(lObj, "url") }
            if (!isValidAnimsterMediaUrl(rawLink)) continue
            val fixed = AnimeSiteHelpers.fixDoubleSlash(AnimeSiteHelpers.resolveUrl(base, rawLink))
            if (!isValidAnimsterMediaUrl(fixed)) continue
            if (hasSeriesEpisodes && !VIDEO_EXT_RE.containsMatchIn(fixed)) continue
            val qName = cleanJsonStr(lObj, "dl-film-name")
              .ifBlank { cleanJsonStr(lObj, "quality-name") }
              .ifBlank { AnimeSiteHelpers.extractQuality(fixed) }
            val fSize = cleanJsonStr(lObj, "dl-film-size")
              .ifBlank { cleanJsonStr(lObj, "serial_size") }
              .ifBlank { cleanJsonStr(lObj, "size") }
            val isFarsi = lObj.optBoolean("farsi", false) || lObj.optInt("farsi", 0) == 1
            val subType = if (isFarsi) "دوبله" else if (cleanJsonStr(lObj, "subtitle").isNotBlank()) "زیرنویس" else ""
            if (seenDl.add(fixed)) {
              downloads.add(
                AnimeDownloadLink(
                  label = "دانلود سینمایی ($qName)" + if (subType.isNotBlank()) " — $subType" else "",
                  quality = qName,
                  size = fSize,
                  subType = subType,
                  season = 1,
                  seasonLabel = "فصل ۱",
                  episode = 0,
                  episodeLabel = "نسخه کامل",
                  url = fixed,
                )
              )
            }
          }
        } else {
          val rawLink = cleanJsonStr(fObj, "dl-film-link")
            .ifBlank { cleanJsonStr(fObj, "quality-dl-link") }
            .ifBlank { cleanJsonStr(fObj, "link") }
            .ifBlank { cleanJsonStr(fObj, "url") }
          if (!isValidAnimsterMediaUrl(rawLink)) continue
          val fixed = AnimeSiteHelpers.fixDoubleSlash(AnimeSiteHelpers.resolveUrl(base, rawLink))
          if (!isValidAnimsterMediaUrl(fixed)) continue
          if (hasSeriesEpisodes && !VIDEO_EXT_RE.containsMatchIn(fixed)) continue
          val qName = cleanJsonStr(fObj, "dl-film-name")
            .ifBlank { cleanJsonStr(fObj, "quality-name") }
            .ifBlank { AnimeSiteHelpers.extractQuality(fixed) }
          val fSize = cleanJsonStr(fObj, "dl-film-size")
            .ifBlank { cleanJsonStr(fObj, "serial_size") }
            .ifBlank { cleanJsonStr(fObj, "size") }
          val isFarsi = fObj.optBoolean("farsi", false) || fObj.optInt("farsi", 0) == 1
          val subType = if (isFarsi) "دوبله" else if (cleanJsonStr(fObj, "subtitle").isNotBlank()) "زیرنویس" else ""
          if (seenDl.add(fixed)) {
            downloads.add(
              AnimeDownloadLink(
                label = "دانلود سینمایی ($qName)" + if (subType.isNotBlank()) " — $subType" else "",
                quality = qName,
                size = fSize,
                subType = subType,
                season = 1,
                seasonLabel = "فصل ۱",
                episode = 0,
                episodeLabel = "نسخه کامل",
                url = fixed,
              )
            )
          }
        }
      }
    }
    // Movie online stream links on post (strictly reject JSON "null" and non-video links on series!)
    val filmOnlineCandidates = listOf(
      "1080p" to cleanJsonStr(post, "online_link_1080"),
      "720p" to cleanJsonStr(post, "online_link_720"),
      "480p" to cleanJsonStr(post, "online_link_480"),
      "HD" to cleanJsonStr(post, "online_link_film"),
    )
    for ((qLabel, rawOnline) in filmOnlineCandidates) {
      if (!isValidAnimsterMediaUrl(rawOnline)) continue
      val fixed = AnimeSiteHelpers.fixDoubleSlash(AnimeSiteHelpers.resolveUrl(base, rawOnline))
      if (!isValidAnimsterMediaUrl(fixed)) continue
      if (hasSeriesEpisodes && !VIDEO_EXT_RE.containsMatchIn(fixed)) continue
      if (seenSt.add(fixed)) {
        val isDirectVid = VIDEO_EXT_RE.containsMatchIn(fixed)
        streams.add(
          AnimeStreamLink(
            label = "پخش آنلاین سینمایی ($qLabel)",
            quality = qLabel,
            season = 1,
            seasonLabel = "فصل ۱",
            episode = 0,
            episodeLabel = "نسخه کامل",
            thumbnail = poster,
            url = fixed,
            playerType = if (isDirectVid) "video" else "web",
          )
        )
      }
    }
    val directMovieLink = cleanJsonStr(post, "link")
    if (isValidAnimsterMediaUrl(directMovieLink)) {
      val fixed = AnimeSiteHelpers.fixDoubleSlash(AnimeSiteHelpers.resolveUrl(base, directMovieLink))
      val allowDirect = isValidAnimsterMediaUrl(fixed) && (!hasSeriesEpisodes || VIDEO_EXT_RE.containsMatchIn(fixed))
      if (allowDirect && seenDl.add(fixed)) {
        downloads.add(
          AnimeDownloadLink(
            label = "دانلود مستقیم (${AnimeSiteHelpers.extractQuality(fixed)})",
            quality = AnimeSiteHelpers.extractQuality(fixed),
            season = 1,
            seasonLabel = "فصل ۱",
            episode = 0,
            episodeLabel = "نسخه کامل",
            url = fixed,
          )
        )
      }
    }

    val malStatus = cleanJsonStr(post.optJSONArray("post_meta")?.optJSONObject(0), "mal_status")
    val notice = if (downloads.isEmpty() && streams.isEmpty() &&
      malStatus.contains("not yet aired", ignoreCase = true)
    ) {
      val yr = year.ifBlank { "آینده" }
      "این عنوان هنوز پخش نشده است (اکران $yr) و به‌محض انتشار لینک‌های دانلود و پخش آن فعال می‌شوند."
    } else ""

    val seasons = AnimeSiteHelpers.buildSeasonBuckets(downloads, streams)
    return AnimeDetailResult(
      siteKey = site.siteKey,
      siteName = site.name,
      url = url,
      title = AnimeSiteHelpers.cleanTitle(title),
      poster = poster,
      description = desc,
      year = year,
      rating = rating,
      genres = genres,
      downloads = downloads,
      streams = streams,
      seasons = seasons,
      notice = notice,
    )
  }

  // ==================== 3) Animex ====================

  internal fun parseAnimexList(
    site: AnimeSiteDto,
    html: String,
    page: Int,
    isSearch: Boolean,
  ): AnimeListResult {
    val doc = Jsoup.parse(html, site.baseUrl)
    val base = site.baseUrl.trimEnd('/')
    val items = mutableListOf<AnimeCardItem>()
    val seen = LinkedHashSet<String>()
    val skipTitles = setOf("انیمکس", "خانه")

    var cards = doc.select("article.type-anime, article[id^=post-]")
      .filter { card -> card.getElementsByTag("article").none { it !== card } }
    if (cards.isEmpty()) {
      cards = doc.select("article")
        .filter { card -> card.getElementsByTag("article").none { it !== card } }
    }

    for (card in cards) {
      val link = card.select("a[href]").firstOrNull { a ->
        val h = a.attr("href").lowercase()
        h.contains("/anime/") && !h.contains("/anime/page/") && !h.contains("/anime/feed/")
      } ?: continue
      val href = AnimeSiteHelpers.resolveUrl(base, link.attr("href"))
      if (href.isBlank() || href == base || href == "$base/") continue
      if (!seen.add(href)) continue

      // On animex.ing both <img> and <h2 class="entry-title"> sit inside the card's single <a>.
      val scopeEl = if (link.selectFirst("img") != null) link else card
      val img = scopeEl.selectFirst("img")
      val poster = extractLazyImgSrc(img, base)

      val slugFallback = runCatching {
        URLDecoder.decode(href.substringBefore('?').trimEnd('/').substringAfterLast('/'), "UTF-8")
      }.getOrDefault("").replace('-', ' ').trim()

      val rawTitle = scopeEl.selectFirst("h2.entry-title, h2, h3, h4")?.text()?.trim()?.ifBlank { null }
        ?: img?.attr("alt")?.trim()?.ifBlank { null }
        ?: link.attr("title").trim().ifBlank { null }
        ?: slugFallback
      if (rawTitle.length < 2) continue
      val cleanedTitle = AnimeSiteHelpers.cleanTitle(rawTitle)
      if (cleanedTitle in skipTitles) continue

      val ratingRaw = card.selectFirst(".sjmrate")?.text()?.trim().orEmpty()
      val rating = AnimeSiteHelpers.cleanValidRating(
        ratingRaw.ifBlank { AnimeSiteHelpers.extractRating(card.text()) }
      )
      val epBadge = card.selectFirst(".ghesmatd .epsse")?.text()?.trim().orEmpty()
      val subBadge = card.selectFirst(".subttt .epsse")?.text()?.trim().orEmpty()
      val badge = listOf(epBadge, subBadge).filter { it.isNotBlank() }.joinToString(" • ")
      val genres = card.select("""a[href*="/genrea/"]""").map { it.text().trim() }.filter { it.isNotBlank() }.distinct().take(4)

      items.add(
        AnimeCardItem(
          siteKey = site.siteKey,
          siteName = site.name,
          title = cleanedTitle,
          url = href,
          poster = poster,
          year = AnimeSiteHelpers.extractYear(card.text()),
          rating = rating,
          badge = badge,
          genres = genres,
        )
      )
    }

    val hasNext =
      doc.selectFirst("""a.next, a[rel=next], a[href*="/page/${page + 1}/"], a[href*="page=${page + 1}"]""") != null ||
        (!isSearch && items.size >= 10)
    return AnimeListResult(items = items, page = page, hasNext = hasNext)
  }

  private fun parseAnimexDetail(site: AnimeSiteDto, url: String, html: String): AnimeDetailResult {
    val doc = Jsoup.parse(html, url)
    stripChrome(doc)
    val base = site.baseUrl.trimEnd('/')
    val title = extractSafeDetailTitle(doc, url)
    // Priority 1: single-anime cover inside .imgpost / img.postimgf (NEVER img.wp-post-image in related cards)
    val primaryImgPoster = extractLazyImgSrc(doc.selectFirst(".imgpost img, img.postimgf"), base)
    val ogPoster = AnimeSiteHelpers.resolveUrl(base, doc.selectFirst("""meta[property="og:image"]""")?.attr("content"))
    val poster = primaryImgPoster.ifBlank { ogPoster }
    val contentDesc = doc.select(".contenctpost p, .contenctpost")
      .map { it.text().trim() }
      .firstOrNull { it.length >= 20 }.orEmpty()
    val metaDesc = doc.selectFirst("""meta[property="og:description"], meta[name="description"]""")?.attr("content")?.trim().orEmpty()
    val jsonLdDesc = extractJsonLdDescription(doc)
    val desc = pickBestDescription(listOf(contentDesc, metaDesc, jsonLdDesc), title)

    val ownGenres = doc.select("""span.timeradif a[href*="/genrea/"], .sectiontwo a[href*="/genrea/"], article header a[href*="/genrea/"]""")
    val genrePool = if (ownGenres.isNotEmpty()) ownGenres else {
      doc.select("""a[href*="/genrea/"]""").filter { a ->
        a.closest(".mobdropdown-container, .row .column, nav, .menu, footer, aside, .sidebar") == null
      }
    }
    val domGenres = genrePool.map { it.text().trim() }.filter { it.isNotBlank() }.distinct().take(8)
    val genres = domGenres.ifEmpty { extractJsonLdGenres(doc) }

    val downloads = mutableListOf<AnimeDownloadLink>()
    // Animex direct download rows already expose an inline native Play button — never duplicate separate stream links
    val streams = emptyList<AnimeStreamLink>()
    val seenCanon = HashSet<String>()

    fun extractFolderTail(rawUrl: String): String {
      val clean = AnimeSiteHelpers.decodeHtmlEntitiesInUrl(rawUrl)
      return runCatching {
        var dp = android.net.Uri.parse(clean).getQueryParameter("dir").orEmpty()
        if (dp.isBlank()) {
          dp = decodeQueryParam(clean, "dir")
        }
        repeat(2) {
          if (dp.contains("%")) {
            val next = runCatching { URLDecoder.decode(dp.replace("+", " "), "UTF-8") }.getOrDefault(dp)
            if (next == dp) return@repeat
            dp = next
          }
        }
        dp.split('/').map { it.trim() }.filter { it.isNotBlank() }.lastOrNull().orEmpty()
      }.getOrDefault("")
    }

    fun processAnchor(a: Element, passOnlyRedirects: Boolean) {
      val rawHref = AnimeSiteHelpers.decodeHtmlEntitiesInUrl(a.attr("href"))
      if (rawHref.isBlank()) return
      val isRedirect = rawHref.contains("animexstream.top", ignoreCase = true) ||
        rawHref.contains("/api/redirect?url=", ignoreCase = true)
      if (passOnlyRedirects != isRedirect) return

      val abs = AnimeSiteHelpers.resolveUrl(base, rawHref)
      val unwrapped = AnimeSiteHelpers.unwrapAnimexRedirect(abs)
      val isDir = unwrapped.contains("?dir=", ignoreCase = true) || unwrapped.contains("&dir=", ignoreCase = true)
      val isVideo = VIDEO_EXT_RE.containsMatchIn(unwrapped)
      if (!isDir && !isVideo) return

      val canonKey = AnimeSiteHelpers.canonicalAnimexKey(unwrapped)
      if (canonKey.isBlank() || !seenCanon.add(canonKey)) return

      // STRICT quality isolation: NEVER pull sibling <li> text from boxEl into quality/codec calculation!
      val rowEl = a.closest("li.dlitems, li, tr, .dl-row") ?: a.parent()
      val rowText = rowEl?.text().orEmpty().ifBlank { a.text() }.trim()
      val folderTail = extractFolderTail(unwrapped)
      val decodedDir = runCatching {
        var d = decodeQueryParam(unwrapped, "dir")
        repeat(2) {
          if (d.contains("%")) {
            val next = runCatching { URLDecoder.decode(d.replace("+", " "), "UTF-8") }.getOrDefault(d)
            if (next == d) return@repeat
            d = next
          }
        }
        d
      }.getOrDefault("")
      val boxHeaderText = rowEl?.closest(".box, .dlbox, .dl-box, .download-box, ul, section")
        ?.selectFirst("h2, h3, h4, .title, .head, .season-title")?.text().orEmpty()
      val season = AnimeSiteHelpers.extractSeason("$folderTail $rowText $decodedDir $boxHeaderText", fallback = 1)
      val episode = if (isDir) 0 else AnimeSiteHelpers.extractEpisode("$rowText $unwrapped", fallback = 0)
      val baseQ = AnimeSiteHelpers.extractQuality(folderTail, fallback = "")
        .ifBlank { AnimeSiteHelpers.extractQuality(rowText, fallback = "") }
        .ifBlank { AnimeSiteHelpers.extractQuality(decodedDir, fallback = "HD") }
      val codecSource = folderTail.ifBlank { rowText }
      val tags = extractCodecAndReleaseTags(codecSource)
      val fullQ = when {
        tags.contains("x265") && !baseQ.contains("x265", true) -> "$baseQ x265"
        tags.contains("10bit") && !baseQ.contains("10bit", true) && !tags.contains("x265") -> "$baseQ 10bit"
        else -> baseQ
      }
      val size = AnimeSiteHelpers.extractSize(rowText)
      val subType = AnimeSiteHelpers.extractSubType("$rowText $decodedDir $boxHeaderText")

      val label = if (isDir) {
        val lastSeg = folderTail.ifBlank { a.text().trim() }.ifBlank { fullQ }
        val tagStr = tags.filterNot { lastSeg.contains(it, ignoreCase = true) }.take(2).joinToString(" • ")
        buildString {
          append("📁 پوشه «$lastSeg»")
          if (tagStr.isNotBlank()) append(" • $tagStr")
        }
      } else {
        val releaseTag = tags.firstOrNull { it == "BluRay" || it == "WEB-DL" }.orEmpty()
        val subTag = tags.firstOrNull { it.contains("زیرنویس") || it.contains("دوبله") || it.contains("سافت") }.orEmpty()
        buildString {
          if (releaseTag.isNotBlank() && episode <= 0) append("نسخه $releaseTag — ")
          else append("${AnimeSiteHelpers.episodeLabel(episode)} — ")
          append(fullQ)
          if (size.isNotBlank()) append(" ($size)")
          if (subTag.isNotBlank()) append(" • $subTag")
        }
      }

      downloads.add(
        AnimeDownloadLink(
          label = label,
          quality = fullQ,
          size = size,
          subType = subType,
          season = season,
          seasonLabel = AnimeSiteHelpers.seasonLabel(season),
          episode = episode,
          episodeLabel = AnimeSiteHelpers.episodeLabel(episode),
          url = unwrapped,
          isDir = isDir,
        )
      )
    }

    // Pass 1: real direct download links first (skip animexstream.top redirects)
    val allAnchors = doc.select("a[href]")
    for (a in allAnchors) processAnchor(a, passOnlyRedirects = false)
    // Pass 2: animexstream.top/api/redirect?url=... ONLY if not already registered canonically
    for (a in allAnchors) processAnchor(a, passOnlyRedirects = true)

    val notice = if (downloads.any { it.isDir }) {
      "لینک‌های این سریال به‌صورت پوشه‌بندی‌شده هستند؛ برای دریافت لیست قسمت‌ها می‌توانید از دکمه «استخراج فایل‌ها» روی هر پوشه استفاده کنید."
    } else ""

    return AnimeDetailResult(
      siteKey = site.siteKey,
      siteName = site.name,
      url = url,
      title = AnimeSiteHelpers.cleanTitle(title),
      poster = poster,
      description = desc,
      year = AnimeSiteHelpers.extractYear(title),
      genres = genres,
      downloads = downloads,
      streams = streams,
      seasons = AnimeSiteHelpers.buildSeasonBuckets(downloads, streams),
      notice = notice,
    )
  }

  fun parseAnimexDirectory(dirUrl: String, html: String, fallbackSeason: Int, fallbackQuality: String): List<AnimeDownloadLink> {
    val doc = Jsoup.parse(html, dirUrl)
    val cleanDirUrl = AnimeSiteHelpers.decodeHtmlEntitiesInUrl(dirUrl)
    val origin = Regex("""^(https?://[^/]+)""", RegexOption.IGNORE_CASE).find(cleanDirUrl)?.groupValues?.get(1)
      ?: cleanDirUrl.trimEnd('/')
    val folderTail = runCatching {
      var dp = decodeQueryParam(cleanDirUrl, "dir")
      repeat(2) {
        if (dp.contains("%")) {
          val next = runCatching { URLDecoder.decode(dp.replace("+", " "), "UTF-8") }.getOrDefault(dp)
          if (next == dp) return@repeat
          dp = next
        }
      }
      dp.split('/').map { it.trim() }.filter { it.isNotBlank() }.lastOrNull().orEmpty()
    }.getOrDefault("")

    val results = mutableListOf<AnimeDownloadLink>()
    val seenCanon = HashSet<String>()
    for (a in doc.select("a[href]")) {
      val rawHref = AnimeSiteHelpers.decodeHtmlEntitiesInUrl(a.attr("href"))
      if (rawHref.isBlank()) continue
      // Relative links inside ?dir=... pages must resolve against origin + "/" rather than appending to the query string
      val resolved = when {
        rawHref.startsWith("?dir=", ignoreCase = true) -> "$origin/$rawHref"
        rawHref.startsWith("http://", true) || rawHref.startsWith("https://", true) || rawHref.startsWith("//") ->
          AnimeSiteHelpers.resolveUrl(cleanDirUrl, rawHref)
        rawHref.startsWith("/") -> AnimeSiteHelpers.resolveUrl(origin, rawHref)
        else -> AnimeSiteHelpers.resolveUrl("$origin/", rawHref)
      }
      if (!VIDEO_EXT_RE.containsMatchIn(resolved)) continue
      val canonKey = AnimeSiteHelpers.canonicalAnimexKey(resolved)
      if (canonKey.isBlank() || !seenCanon.add(canonKey)) continue

      val text = a.text().trim()
      val fileSegment = resolved.substringBefore('?').substringAfterLast('/')
      val decodedFile = runCatching {
        URLDecoder.decode(fileSegment, "UTF-8")
      }.getOrDefault(fileSegment).ifBlank { text }.trim()
      val qualitySource = "$decodedFile $folderTail $fallbackQuality"
      val s = AnimeSiteHelpers.extractSeason("$decodedFile $folderTail $text", fallback = fallbackSeason)
      val ep = AnimeSiteHelpers.extractEpisode(decodedFile, fallback = AnimeSiteHelpers.extractEpisode(text, fallback = 0))
      val baseQ = AnimeSiteHelpers.extractQuality(decodedFile, fallback = "")
        .ifBlank { AnimeSiteHelpers.extractQuality(folderTail, fallback = "") }
        .ifBlank { AnimeSiteHelpers.extractQuality(fallbackQuality, fallback = fallbackQuality.ifBlank { "HD" }) }
      val tags = extractCodecAndReleaseTags(qualitySource)
      val q = when {
        tags.contains("x265") && !baseQ.contains("x265", true) -> "$baseQ x265"
        tags.contains("10bit") && !baseQ.contains("10bit", true) && !tags.contains("x265") -> "$baseQ 10bit"
        else -> baseQ
      }
      val sz = AnimeSiteHelpers.extractSize("${a.text()} ${a.parent()?.text().orEmpty()}")
      val ctx = "$decodedFile $text $folderTail"
      val subType = when {
        ctx.contains("[SS]", ignoreCase = true) -> "زیرنویس (سافت‌ساب)"
        ctx.contains("[HS]", ignoreCase = true) -> "زیرنویس چسبیده"
        ctx.contains("[DUB]", ignoreCase = true) -> "دوبله فارسی"
        else -> AnimeSiteHelpers.extractSubType(ctx)
      }
      val shortName = decodedFile.removeSuffix(".mkv").removeSuffix(".mp4").take(42)
      val label = buildString {
        append("${AnimeSiteHelpers.seasonLabel(s)} • ${AnimeSiteHelpers.episodeLabel(ep)} ($q)")
        if (sz.isNotBlank()) append(" — $sz")
        if (tags.contains("10bit") && !q.contains("10bit", true)) append(" [10bit]")
        if (ep <= 0 && shortName.isNotBlank()) append(" • $shortName")
      }
      results.add(
        AnimeDownloadLink(
          label = label,
          quality = q,
          size = sz,
          subType = subType,
          season = s,
          seasonLabel = AnimeSiteHelpers.seasonLabel(s),
          episode = ep,
          episodeLabel = AnimeSiteHelpers.episodeLabel(ep),
          url = resolved,
          isDir = false,
        )
      )
    }
    return results.sortedWith(compareBy<AnimeDownloadLink> { it.season }.thenBy { it.episode })
  }

  // ==================== 4) F2MTV ====================

  private val F2MTV_CDN_RE = Regex("""abrtech\.top|dadenegar\.top|//dl\d*\.|/dl/|[?&]dl=""", RegexOption.IGNORE_CASE)
  private val F2MTV_BAD_RE = Regex(
    """/profile/|[?&]playit=|trailer|teaser|preview|\.apk($|\?)|subzone\.ir|t\.me/|instagram\.com|kmplayer\.png""",
    RegexOption.IGNORE_CASE,
  )
  private val F2MTV_TRAILER_URL_RE = Regex("""trailer|teaser|preview|_trailer\.mp4|\.t\.mp4|/trailers/""", RegexOption.IGNORE_CASE)
  private val F2MTV_TRAILER_TEXT_RE = Regex("""تریلر|تیزر|پیش‌نمایش|پیش\s*نمایش""", RegexOption.IGNORE_CASE)
  private val F2MTV_MEDIA_EXT_RE = Regex("""\.(?:mkv|mp4|avi|mov|webm|mka|m3u8)(?:\?|$)""", RegexOption.IGNORE_CASE)
  private val F2MTV_AUDIO_EXT_RE = Regex("""\.(?:mka|mp3|aac)(?:\?|$)""", RegexOption.IGNORE_CASE)
  private val F2MTV_ONCLICK_URL_RE = Regex("""handleDownloadClick\(\s*['"](https?://[^'"]+)['"]""", RegexOption.IGNORE_CASE)
  private val F2MTV_EP_PARAM_RE = Regex("""[?&]episode=(\d+)""", RegexOption.IGNORE_CASE)

  internal fun isF2mTrailer(url: String, contextText: String): Boolean {
    return F2MTV_TRAILER_URL_RE.containsMatchIn(url) || F2MTV_TRAILER_TEXT_RE.containsMatchIn(contextText)
  }

  private fun isInsideF2mTrailerContainer(el: org.jsoup.nodes.Element): Boolean {
    var cur: org.jsoup.nodes.Element? = el
    while (cur != null) {
      val tag = cur.tagName().lowercase()
      if (tag == "video") return true
      val cls = cur.className().lowercase()
      val id = cur.id().lowercase()
      if (cls.contains("trailer") || id.contains("trailer") ||
        cls.contains("entry-trailer") || cls.contains("video-trailer")
      ) {
        return true
      }
      cur = cur.parent()
    }
    return false
  }

  private fun extractF2mOnClickUrl(el: org.jsoup.nodes.Element): String {
    val onclick = el.attr("onclick")
    if (onclick.isBlank()) return ""
    return F2MTV_ONCLICK_URL_RE.find(onclick)?.groupValues?.get(1)?.trim().orEmpty()
  }

  private fun extractF2mMetaValue(li: org.jsoup.nodes.Element, keyFa: String): String {
    return li.select("span")
      .firstOrNull { it.text().contains(keyFa) }
      ?.nextElementSibling()?.text()?.trim().orEmpty()
  }

  private fun parseF2mtvList(site: AnimeSiteDto, html: String, page: Int): AnimeListResult {
    val doc = Jsoup.parse(html, site.baseUrl)
    val items = mutableListOf<AnimeCardItem>()
    val seen = LinkedHashSet<String>()
    val base = site.baseUrl.trimEnd('/')

    for (card in doc.select("article.entry, article, .post, .movie-item, .series-item, [class*=post-item]")) {
      if (card.closest(".slider, .carousel, .swiper, .owl-carousel, aside, .sidebar, .related, .related-posts, .similar") != null) continue
      if (card.getElementsByTag("article").any { it !== card }) continue
      val link = card.selectFirst("a.stretched-link[href]")
        ?: card.selectFirst("h2.entry-title a[href]")
        ?: card.selectFirst("""a[href*="/series/"], a[href*="/movies/"]""")
        ?: continue
      val href = AnimeSiteHelpers.resolveUrl(base, link.attr("href"))
      if (href.contains("/genres/", ignoreCase = true) || href.contains("/category/", ignoreCase = true)) continue
      if (!seen.add(href)) continue

      val img = card.selectFirst("figure.entry-cover img") ?: card.selectFirst("img")
      val rawPoster = img?.attr("data-src")?.ifBlank { null }
        ?: img?.attr("data-lazy-src")?.ifBlank { null }
        ?: img?.attr("src").orEmpty()
      val poster = AnimeSiteHelpers.resolveUrl(base, rawPoster)

      val rawTitle = card.selectFirst("h2.entry-title")?.text()?.trim()?.ifBlank { null }
        ?: card.selectFirst("figure.entry-cover figcaption")?.text()?.trim()?.ifBlank { null }
        ?: card.selectFirst("h2, h3, .title")?.text()?.trim()?.ifBlank { null }
        ?: link.attr("title").trim().ifBlank { null }
        ?: img?.attr("alt")?.trim().orEmpty()
      if (rawTitle.length < 2) continue

      val text = card.text()
      val hasDubIcon = card.selectFirst("""i.icon[title*="دوبله"]""") != null
      val epBadge = Regex("""قسمت\s*[\d۰-۹]+\s*فصل\s*[\d۰-۹]+|فصل\s*[\d۰-۹]+\s*قسمت\s*[\d۰-۹]+""")
        .find(text)?.value.orEmpty()
      val badge = when {
        hasDubIcon && epBadge.isNotBlank() -> "دوبله • $epBadge"
        hasDubIcon -> "دوبله فارسی"
        else -> epBadge
      }
      items.add(
        AnimeCardItem(
          siteKey = site.siteKey,
          siteName = site.name,
          title = AnimeSiteHelpers.cleanTitle(rawTitle),
          url = href,
          poster = poster,
          year = AnimeSiteHelpers.extractYear(text),
          rating = AnimeSiteHelpers.cleanValidRating(AnimeSiteHelpers.extractRating(text)),
          badge = badge,
        )
      )
    }
    val hasNext = doc.selectFirst("""a.next, a[rel=next], a[href*="/page/${page + 1}/"]""") != null || items.size >= 10
    return AnimeListResult(items = items, page = page, hasNext = hasNext)
  }

  private fun joinUrlAndToken(baseUrl: String, relPath: String, playitId: Long): String {
    val joined = if (relPath.startsWith("http://", true) || relPath.startsWith("https://", true)) {
      relPath.trim()
    } else {
      "${baseUrl.trimEnd('/')}/${relPath.trim().trimStart('/')}"
    }
    if (playitId > 0L && !Regex("""[?&]v=""").containsMatchIn(joined)) {
      val sep = if (joined.contains("?")) "&" else "?"
      return "${joined}${sep}v=$playitId"
    }
    return joined
  }

  private fun formatSizeMb(sizeMb: Double): String {
    if (sizeMb <= 0.0) return ""
    return if (sizeMb >= 1024.0) {
      String.format(Locale.US, "%.2f GB", sizeMb / 1024.0)
    } else {
      "${sizeMb.toInt().coerceAtLeast(1)} MB"
    }
  }

  private fun parseF2mtvDetail(site: AnimeSiteDto, url: String, html: String): AnimeDetailResult {
    // Bot-Challenge Guard (Anubis / Cloudflare) — never cache or emit false login errors!
    if (isF2mBotChallengeHtml(html)) {
      return AnimeDetailResult(
        siteKey = site.siteKey,
        siteName = site.name,
        url = url,
        title = site.name.ifBlank { "F2MTV" },
        poster = "",
        notice = "سایت F2MTV در این لحظه چالش امنیتی موقت نمایش داد — چند ثانیه بعد روی تازه‌سازی بزنید یا صفحه اصلی منبع را باز کنید.",
      )
    }

    val doc = Jsoup.parse(html, url)
    stripChrome(doc)
    val base = site.baseUrl.trimEnd('/')
    val title = extractSafeDetailTitle(doc, url)
    val ogPoster = AnimeSiteHelpers.resolveUrl(base, doc.selectFirst("""meta[property="og:image"]""")?.attr("content"))
    val coverImgPoster = if (ogPoster.isBlank()) {
      val safeCover = doc.select("figure.entry-cover img")
        .firstOrNull { !isInsideExcludedPosterContainer(it) && extractLazyImgSrc(it, base).isNotBlank() }
      extractLazyImgSrc(safeCover, base)
    } else ""
    val poster = ogPoster.ifBlank { coverImgPoster }
    val metaDesc = doc.selectFirst("""meta[property="og:description"], meta[name="description"]""")?.attr("content")?.trim().orEmpty()
    val bodyDesc = if (metaDesc.isBlank() || isGenericSiteDescription(metaDesc, title)) {
      doc.select(".entry-content p, .story p, .story, .plot, .synopsis")
        .map { it.text().trim() }
        .firstOrNull { it.length >= 20 && !isGenericSiteDescription(it, title) }.orEmpty()
    } else ""
    val desc = pickBestDescription(listOf(metaDesc, bodyDesc), title)
    val genres = doc.select("""a[href*="/genres/"]""")
      .filter { it.closest("header, nav, footer, aside, .sidebar, .menu") == null }
      .map { it.text().trim() }
      .filter { it.isNotBlank() }
      .distinct()
      .take(10)

    val downloads = mutableListOf<AnimeDownloadLink>()
    val streams = mutableListOf<AnimeStreamLink>()
    val seen = HashSet<String>()
    val vTokenRe = Regex("""[?&]v=\d+""")

    fun recordLink(
      rawHref: String,
      rowContext: String,
      seasonOverride: Int = 0,
      episodeOverride: Int = 0,
      qualityOverride: String = "",
      encoderOverride: String = "",
      sizeOverride: String = "",
      editionOverride: String = "",
    ) {
      val href = AnimeSiteHelpers.resolveUrl(base, rawHref)
      if (href.isBlank() || F2MTV_BAD_RE.containsMatchIn(href)) return
      if (!href.startsWith("http://", true) && !href.startsWith("https://", true)) return
      if (isF2mTrailer(href, rowContext)) return
      val dedupKey = href.replace(vTokenRe, "")
      if (!seen.add(dedupKey)) return

      val fullCtx = "$editionOverride $rowContext $href"
      val season = if (seasonOverride > 0) seasonOverride else AnimeSiteHelpers.extractSeason(fullCtx, fallback = 1)
      val episode = if (episodeOverride > 0) episodeOverride else AnimeSiteHelpers.extractEpisode("$rowContext $href", fallback = 0)
      val quality = if (qualityOverride.isNotBlank()) {
        AnimeSiteHelpers.extractQuality(qualityOverride, fallback = qualityOverride.trim())
      } else {
        AnimeSiteHelpers.extractQuality(fullCtx)
      }
      val size = sizeOverride.ifBlank { AnimeSiteHelpers.extractSize(rowContext) }
      val subType = editionOverride.ifBlank { AnimeSiteHelpers.extractSubType(fullCtx) }
      val cleanEncoder = encoderOverride.trim().takeIf {
        it.isNotBlank() &&
          !it.equals(quality, ignoreCase = true) &&
          !it.equals("Film2Media", ignoreCase = true)
      }.orEmpty()
      val isAudioOnly = F2MTV_AUDIO_EXT_RE.containsMatchIn(href) ||
        quality.contains("صوت دوبله", ignoreCase = true) ||
        rowContext.contains("صوت دوبله", ignoreCase = true)
      val isDirectFile = VIDEO_EXT_RE.containsMatchIn(href) || F2MTV_CDN_RE.containsMatchIn(href)
      val sLabel = AnimeSiteHelpers.seasonLabel(season)
      val eLabel = AnimeSiteHelpers.episodeLabel(episode)

      downloads.add(
        AnimeDownloadLink(
          label = buildString {
            append("$sLabel • $eLabel ($quality)")
            if (cleanEncoder.isNotBlank()) append(" • $cleanEncoder")
            if (size.isNotBlank()) append(" — $size")
            if (subType.isNotBlank()) append(" • $subType")
          },
          quality = quality,
          size = size,
          subType = subType,
          season = season,
          seasonLabel = sLabel,
          episode = episode,
          episodeLabel = eLabel,
          url = href,
        )
      )
      if (!isAudioOnly) {
        streams.add(
          AnimeStreamLink(
            label = "$sLabel • $eLabel — پخش آنلاین ($quality)",
            quality = quality,
            season = season,
            seasonLabel = sLabel,
            episode = episode,
            episodeLabel = eLabel,
            thumbnail = poster,
            url = href,
            playerType = if (isDirectFile) "video" else "web",
          )
        )
      }
    }

    fun detectEdition(dlList: Element): String {
      val headText = dlList.selectFirst("p.title, .title, h2, h3, h4, .fdl-qh")?.text()?.trim().orEmpty()
      val cls = dlList.className().lowercase()
      val dataTab = dlList.attr("data-tab").lowercase()
      return when {
        dataTab.contains("dub") || cls.contains("dubbled") || cls.contains("dub") || headText.contains("دوبله") -> "دوبله فارسی"
        dataTab.contains("sub") || cls.contains("hardsub") || cls.contains("sub") || headText.contains("زیرنویس") -> "زیرنویس فارسی چسبیده"
        dataTab.contains("orig") || headText.contains("زبان اصلی") -> "زبان اصلی"
        headText.isNotBlank() -> AnimeSiteHelpers.extractSubType(headText)
        else -> ""
      }
    }

    // Layer 0A: Dec 2026 #downloads .fdl Series JSON schema ("base" + seasons[].types.{sub,dub,hardsub,softsub,more}[] with q/spec/eps)
    val tabLabels = LinkedHashMap<String, String>()
    for (btn in doc.select("button.fdl-tab[data-type], .fdl-tab[data-type]")) {
      val tKey = btn.attr("data-type").trim().lowercase()
      val tText = btn.text().trim()
      if (tKey.isNotBlank() && tText.isNotBlank()) tabLabels[tKey] = tText
    }
    val seasonLabels = doc.select("button.fdl-season[data-season], .fdl-season[data-season]")
      .map { it.text().trim() }

    fun f2mEditionForType(typeKey: String, rawLabel: String = ""): String {
      val k = typeKey.lowercase()
      val tabLabel = tabLabels[k].orEmpty()
      return when {
        k == "dub" || tabLabel.contains("دوبله") && !tabLabel.contains("صوت") -> "دوبله فارسی"
        k == "more" || tabLabel.contains("صوت دوبله") -> "صوت دوبله فارسی"
        k == "softsub" || tabLabel.contains("سافت") -> "زیرنویس فارسی"
        k == "sub" || k == "hardsub" || tabLabel.contains("چسبیده") -> "زیرنویس فارسی چسبیده"
        rawLabel.contains("دوبله", true) -> "دوبله فارسی"
        rawLabel.contains("زیرنویس", true) -> "زیرنویس فارسی چسبیده"
        tabLabel.isNotBlank() -> tabLabel
        else -> AnimeSiteHelpers.extractSubType(rawLabel)
      }
    }

    val jsonCandidates = mutableListOf<String>()
    doc.select("#downloads .fdl script[type=application/json], .fdl script[type=application/json], script[type=application/json]")
      .forEach { script ->
        val raw = script.data().ifBlank { script.html() }.trim()
        if (raw.startsWith("{") && raw.contains("\"seasons\"")) jsonCandidates.add(raw)
      }
    if (jsonCandidates.isEmpty()) {
      Regex("""<script[^>]*type=["']application/json["'][^>]*>([\s\S]*?)</script>""", RegexOption.IGNORE_CASE)
        .findAll(html)
        .forEach { m ->
          val raw = m.groupValues[1].trim()
          if (raw.startsWith("{") && raw.contains("\"seasons\"") &&
            (raw.contains("\"base\"") || raw.contains("\"bases\""))
          ) {
            jsonCandidates.add(raw)
          }
        }
    }

    for (jsonRaw in jsonCandidates) {
      val root = runCatching { JSONObject(jsonRaw) }.getOrNull() ?: continue
      val baseMap = root.optJSONObject("base") ?: root.optJSONObject("bases") ?: continue
      var fallbackBase = ""
      val baseKeys = baseMap.keys()
      while (baseKeys.hasNext()) {
        val bk = baseKeys.next()
        val bv = baseMap.optString(bk, "").trim()
        if (bv.startsWith("http://", true) || bv.startsWith("https://", true)) {
          fallbackBase = bv
          break
        }
      }
      val seasonsArr = root.optJSONArray("seasons") ?: continue
      for (sIdx in 0 until seasonsArr.length()) {
        val seasonObj = seasonsArr.optJSONObject(sIdx) ?: continue
        val seasonTitle = cleanJsonStr(seasonObj, "title").ifBlank { seasonLabels.getOrNull(sIdx).orEmpty() }
        val seasonNum = seasonObj.optInt("num", 0)
          .takeIf { it > 0 }
          ?: seasonObj.optInt("season", 0).takeIf { it > 0 }
          ?: AnimeSiteHelpers.extractSeason(seasonTitle, fallback = sIdx + 1)

        fun processQualityObject(qObj: JSONObject, typeKey: String) {
          val qName = cleanJsonStr(qObj, "q")
            .ifBlank { cleanJsonStr(qObj, "label") }
            .ifBlank { cleanJsonStr(qObj, "quality") }
          val spec = cleanJsonStr(qObj, "spec").ifBlank { cleanJsonStr(qObj, "encoder") }
          val rawEd = cleanJsonStr(qObj, "edition")
            .ifBlank { cleanJsonStr(qObj, "dub") }
            .ifBlank { cleanJsonStr(qObj, "sub") }
          val edition = if (typeKey.isNotBlank()) f2mEditionForType(typeKey, rawEd) else {
            when {
              rawEd.contains("دوبله", true) || rawEd.equals("dub", true) || (rawEd.equals("true", true) && qObj.has("dub")) -> "دوبله فارسی"
              rawEd.contains("زیرنویس", true) || rawEd.equals("sub", true) || rawEd.equals("hardsub", true) -> "زیرنویس فارسی چسبیده"
              rawEd.contains("زبان اصلی", true) -> "زبان اصلی"
              else -> AnimeSiteHelpers.extractSubType("$seasonTitle $qName $rawEd")
            }
          }
          val epsArr = qObj.optJSONArray("eps") ?: qObj.optJSONArray("items") ?: return
          for (iIdx in 0 until epsArr.length()) {
            val tuple = epsArr.optJSONArray(iIdx) ?: continue
            if (tuple.length() < 7) continue
            val epFrom = tuple.optInt(0, 0)
            val epTo = tuple.optInt(1, epFrom)
            val sizeMb = tuple.optDouble(3, 0.0)
            val baseKey = tuple.opt(5)?.toString().orEmpty().trim()
            val relPath = tuple.optString(6, "").trim()
            val playitId = if (tuple.length() >= 8) tuple.optLong(7, 0L) else 0L
            val cdnBase = baseMap.optString(baseKey, "").trim().ifBlank { fallbackBase }
            if (cdnBase.isBlank() || relPath.isBlank()) continue
            val directUrl = joinUrlAndToken(cdnBase, relPath, playitId)
            val epRangeLabel = if (epTo > epFrom && epFrom > 0) {
              "قسمت ${AnimeSiteHelpers.toPersianDigits(epFrom)} تا ${AnimeSiteHelpers.toPersianDigits(epTo)}"
            } else {
              AnimeSiteHelpers.episodeLabel(epFrom)
            }
            val sizeStr = formatSizeMb(sizeMb)
            val rowCtx = "$seasonTitle $epRangeLabel $qName $spec $edition $relPath"
            recordLink(
              rawHref = directUrl,
              rowContext = rowCtx,
              seasonOverride = seasonNum,
              episodeOverride = epFrom.coerceAtLeast(0),
              qualityOverride = qName,
              encoderOverride = spec,
              sizeOverride = sizeStr,
              editionOverride = edition,
            )
            if (epTo > epFrom && epFrom > 0 && downloads.isNotEmpty() && downloads.last().url == directUrl) {
              val lastDl = downloads.removeAt(downloads.lastIndex)
              downloads.add(
                lastDl.copy(
                  episodeLabel = epRangeLabel,
                  label = lastDl.label.replace(AnimeSiteHelpers.episodeLabel(epFrom), epRangeLabel),
                )
              )
              val lastStIdx = streams.indexOfLast { it.url == directUrl }
              if (lastStIdx >= 0) {
                val st = streams[lastStIdx]
                streams[lastStIdx] = st.copy(
                  episodeLabel = epRangeLabel,
                  label = st.label.replace(AnimeSiteHelpers.episodeLabel(epFrom), epRangeLabel),
                )
              }
            }
          }
        }

        val typesObj = seasonObj.optJSONObject("types")
        if (typesObj != null) {
          val tKeys = typesObj.keys()
          while (tKeys.hasNext()) {
            val typeKey = tKeys.next()
            val arr = typesObj.optJSONArray(typeKey) ?: continue
            for (qIdx in 0 until arr.length()) {
              val qObj = arr.optJSONObject(qIdx) ?: continue
              processQualityObject(qObj, typeKey)
            }
          }
        } else {
          val qualitiesArr = seasonObj.optJSONArray("qualities") ?: continue
          for (qIdx in 0 until qualitiesArr.length()) {
            val qObj = qualitiesArr.optJSONObject(qIdx) ?: continue
            processQualityObject(qObj, "")
          }
        }
      }
    }

    // Layer 0A-DOM fallback: Dec 2026 #downloads ul.fdl-eps li.fdl-ep
    if (downloads.isEmpty()) {
      for (li in doc.select("#downloads ul.fdl-eps li.fdl-ep, ul.fdl-eps li.fdl-ep")) {
        if (isInsideF2mTrailerContainer(li)) continue
        val panel = li.closest("[data-type], .fdl-panel, .fdl-tab-panel")
        val typeKey = panel?.attr("data-type").orEmpty()
        val edition = if (typeKey.isNotBlank()) f2mEditionForType(typeKey) else panel?.let { detectEdition(it) }.orEmpty()
        val rowText = li.text()
        for (el in li.select("a.fdl-dl[href], a.fdl-main[href], button[data-copy], button[data-km], a[href]")) {
          if (el.hasClass("require-login") || isInsideF2mTrailerContainer(el)) continue
          val rawHref = el.attr("href").trim().takeIf { it.isNotBlank() && it != "#" && !it.startsWith("javascript:", true) }
            ?: el.attr("data-copy").trim().takeIf { it.startsWith("http", true) }
            ?: el.attr("data-km").trim().takeIf { it.startsWith("http", true) }
            ?: extractF2mOnClickUrl(el)
          if (rawHref.isBlank()) continue
          if (rawHref.contains("?playit=", true) || rawHref.contains("/profile/", true)) continue
          val isMedia = el.hasClass("fdl-dl") || el.hasClass("fdl-main") || el.hasAttr("data-copy") || el.hasAttr("data-km") ||
            F2MTV_MEDIA_EXT_RE.containsMatchIn(rawHref) || F2MTV_CDN_RE.containsMatchIn(rawHref)
          if (!isMedia) continue
          recordLink(
            rawHref = rawHref,
            rowContext = "$edition $rowText ${el.text()}",
            editionOverride = edition,
          )
        }
      }
    }

    // Layer 0b: Movies .fdl-tab / .fdl-list / section.fdl-q / .fdl-row DOM parser
    val fdlSections = doc.select("#downloads .fdl section.fdl-q, .fdl section.fdl-q, section.fdl-q, #downloads .fdl .fdl-list, .fdl .fdl-list")
    val processedFdl = HashSet<Element>()
    for (sec in fdlSections) {
      if (isInsideF2mTrailerContainer(sec) || !processedFdl.add(sec)) continue
      // Skip outer .fdl-list if it contains section.fdl-q children (we'll process each section directly)
      if (sec.hasClass("fdl-list") && sec.selectFirst("section.fdl-q") != null) continue
      val tabParent = sec.closest(".fdl-panel, .fdl-tab-panel, [data-tab]") ?: sec.parent()
      val tabLabel = tabParent?.let { detectEdition(it) }.orEmpty()
      val headEdition = detectEdition(sec).ifBlank { tabLabel }
      val qHead = sec.selectFirst(".fdl-qh")?.text()?.trim().orEmpty()
      val qMeta = sec.selectFirst(".fdl-q-meta")?.text()?.trim().orEmpty()
      val secQuality = AnimeSiteHelpers.extractQuality("$qHead $qMeta", fallback = "")
      val secSize = AnimeSiteHelpers.extractSize("$qHead $qMeta")
      val secEncoder = Regex("""(?:PaHe|PSA|RARBG|RMTeam|YTS|YIFY|ShAaNiG|x265|HEVC|10bit|WEB-DL|BluRay)""", RegexOption.IGNORE_CASE)
        .find("$qHead $qMeta")?.value.orEmpty()

      val fdlRows = sec.select(".fdl-row")
      val iter = if (fdlRows.isNotEmpty()) fdlRows else listOf(sec)
      for (row in iter) {
        if (isInsideF2mTrailerContainer(row)) continue
        val rowText = "$qHead $qMeta ${row.text()}"
        val rowQuality = AnimeSiteHelpers.extractQuality(row.text(), fallback = secQuality)
        val rowSize = AnimeSiteHelpers.extractSize(row.text()).ifBlank { secSize }
        for (a in row.select("a[download][href], a.fdl-btn[href], a[href*=\".mkv\"], a[href*=\".mp4\"], a[href]")) {
          if (a.hasClass("require-login") || isInsideF2mTrailerContainer(a)) continue
          val rawHref = a.attr("href").trim()
          if (rawHref.isBlank() || rawHref == "#" || rawHref.startsWith("javascript:", true)) continue
          if (rawHref.contains("?playit=", true) || rawHref.contains("/profile/", true)) continue
          val isMedia = a.hasAttr("download") || a.hasClass("fdl-btn") ||
            F2MTV_MEDIA_EXT_RE.containsMatchIn(rawHref) || F2MTV_CDN_RE.containsMatchIn(rawHref)
          if (!isMedia) continue
          recordLink(
            rawHref = rawHref,
            rowContext = "$headEdition $qHead $qMeta ${a.text()}",
            qualityOverride = rowQuality,
            encoderOverride = secEncoder,
            sizeOverride = rowSize,
            editionOverride = headEdition,
          )
        }
      }
    }

    // Layer 1: Dedicated Film2Media series structure (div.download-season -> .download-list -> li -> .series-downloaditems -> .d-flex)
    val processedLists = HashSet<Element>()
    val seasonBlocks = doc.select("div.download-season, [class*=download-season]")
    for ((sIdx, seasonEl) in seasonBlocks.withIndex()) {
      if (isInsideF2mTrailerContainer(seasonEl)) continue
      val seasonHeadText = (
        seasonEl.children().firstOrNull {
          it.tagName().equals("button", true) ||
            (it.tagName().equals("a", true) && it.hasAttr("aria-controls"))
        } ?: seasonEl.selectFirst("button[data-bs-toggle=collapse], .season-title, h2, h3, button")
      )?.text()?.trim().orEmpty()
      val seasonNum = AnimeSiteHelpers.extractSeason(seasonHeadText, fallback = sIdx + 1)

      for (dlList in seasonEl.select(".download-list")) {
        if (isInsideF2mTrailerContainer(dlList)) continue
        processedLists.add(dlList)
        val edition = detectEdition(dlList)

        for (li in dlList.select("li")) {
          if (isInsideF2mTrailerContainer(li)) continue
          val qVal = extractF2mMetaValue(li, "کیفیت")
          val encVal = extractF2mMetaValue(li, "انکودر")
          val sizeVal = extractF2mMetaValue(li, "حجم")
          val liText = li.text()
          var foundInLi = false

          val seriesItemsBox = li.selectFirst(".series-downloaditems")
          if (seriesItemsBox != null) {
            val flexRows = seriesItemsBox.select(".d-flex")
            for (row in flexRows) {
              if (isInsideF2mTrailerContainer(row)) continue
              var fallbackEp = 0
              val loginLink = row.selectFirst("a.require-login[href]")
              if (loginLink != null) {
                val epRaw = F2MTV_EP_PARAM_RE.find(loginLink.attr("href"))?.groupValues?.get(1)?.toIntOrNull()
                if (epRaw != null && epRaw >= 0) fallbackEp = epRaw + 1
              }
              val rowText = row.text()
              for (a in row.select("a")) {
                if (a.hasClass("require-login")) continue
                val rawHrefAttr = a.attr("href").trim()
                val candidateUrl = if (rawHrefAttr.isBlank() || rawHrefAttr == "#" || rawHrefAttr.startsWith("javascript:", true)) {
                  extractF2mOnClickUrl(a)
                } else {
                  rawHrefAttr
                }
                if (candidateUrl.isBlank()) continue
                val isMedia = F2MTV_MEDIA_EXT_RE.containsMatchIn(candidateUrl) || F2MTV_CDN_RE.containsMatchIn(candidateUrl)
                if (!isMedia) continue
                val resolvedCandidate = AnimeSiteHelpers.resolveUrl(base, candidateUrl)
                val epNum = AnimeSiteHelpers.extractEpisode("$rowText ${a.text()} $resolvedCandidate", fallback = fallbackEp)
                recordLink(
                  rawHref = candidateUrl,
                  rowContext = "$seasonHeadText $rowText ${a.text()}",
                  seasonOverride = seasonNum,
                  episodeOverride = epNum,
                  qualityOverride = qVal,
                  encoderOverride = encVal,
                  sizeOverride = sizeVal,
                  editionOverride = edition,
                )
                foundInLi = true
              }
            }
          } else {
            for (a in li.select("a")) {
              if (a.hasClass("require-login") || isInsideF2mTrailerContainer(a)) continue
              val rawHrefAttr = a.attr("href").trim()
              val candidateUrl = if (rawHrefAttr.isBlank() || rawHrefAttr == "#" || rawHrefAttr.startsWith("javascript:", true)) {
                extractF2mOnClickUrl(a)
              } else {
                rawHrefAttr
              }
              if (candidateUrl.isBlank()) continue
              val isMedia = F2MTV_MEDIA_EXT_RE.containsMatchIn(candidateUrl) || F2MTV_CDN_RE.containsMatchIn(candidateUrl) || a.hasAttr("download")
              if (!isMedia) continue
              recordLink(
                rawHref = candidateUrl,
                rowContext = "$seasonHeadText $liText ${a.text()}",
                seasonOverride = seasonNum,
                qualityOverride = qVal,
                encoderOverride = encVal,
                sizeOverride = sizeVal,
                editionOverride = edition,
              )
              foundInLi = true
            }
          }

          if (!foundInLi) {
            val textarea = li.selectFirst("label.bulkcopy_series textarea, textarea")
            val bulkText = textarea?.text().orEmpty().ifBlank { textarea?.`val`().orEmpty() }
            if (bulkText.isNotBlank()) {
              bulkText.lineSequence().map { it.trim() }.filter { it.startsWith("http", true) }.forEachIndexed { idx, lineUrl ->
                val epNum = AnimeSiteHelpers.extractEpisode(lineUrl, fallback = idx + 1)
                recordLink(
                  rawHref = lineUrl,
                  rowContext = "$seasonHeadText $edition $lineUrl",
                  seasonOverride = seasonNum,
                  episodeOverride = epNum,
                  qualityOverride = qVal,
                  encoderOverride = encVal,
                  sizeOverride = sizeVal,
                  editionOverride = edition,
                )
              }
            }
          }
        }
      }
    }

    // Layer 2: Movies & standalone .download-list blocks outside .download-season
    for (dlList in doc.select(".download-list, .dl-box, .download-box, [class*=download-list], [class*=dlbox]")) {
      if (dlList in processedLists || isInsideF2mTrailerContainer(dlList)) continue
      val edition = detectEdition(dlList)
      val rows = dlList.select("li, tr, .dl-row, .item")
      val rowIter = if (rows.isNotEmpty()) rows else listOf(dlList)
      for (row in rowIter) {
        if (isInsideF2mTrailerContainer(row)) continue
        val qVal = extractF2mMetaValue(row, "کیفیت")
        val encVal = extractF2mMetaValue(row, "انکودر")
        val sizeVal = extractF2mMetaValue(row, "حجم")
        val rowText = row.text()
        for (a in row.select("a")) {
          if (a.hasClass("require-login") || isInsideF2mTrailerContainer(a)) continue
          val rawHrefAttr = a.attr("href").trim()
          val candidateUrl = if (rawHrefAttr.isBlank() || rawHrefAttr == "#" || rawHrefAttr.startsWith("javascript:", true)) {
            extractF2mOnClickUrl(a)
          } else {
            rawHrefAttr
          }
          if (candidateUrl.isBlank()) continue
          val aText = a.text().trim()
          val isMedia = a.hasAttr("download") ||
            F2MTV_MEDIA_EXT_RE.containsMatchIn(candidateUrl) ||
            F2MTV_CDN_RE.containsMatchIn(candidateUrl) ||
            aText.contains("دانلود") ||
            aText.contains("لینک مستقیم")
          if (!isMedia) continue
          recordLink(
            rawHref = candidateUrl,
            rowContext = "$edition $rowText $aText",
            qualityOverride = qVal,
            encoderOverride = encVal,
            sizeOverride = sizeVal,
            editionOverride = edition,
          )
        }
      }
    }

    // Layer 3: Safe non-trailer fallback ONLY when structured extraction returned nothing
    if (downloads.isEmpty()) {
      for (el in doc.select("a[href], [data-url], [data-href], [data-link], [data-copy], [data-km], [onclick*=handleDownloadClick]")) {
        if (el.hasClass("require-login") || isInsideF2mTrailerContainer(el)) continue
        val rawHref = el.attr("href").trim().takeIf { it.isNotBlank() && it != "#" && !it.startsWith("javascript:", true) }
          ?: extractF2mOnClickUrl(el).takeIf { it.isNotBlank() }
          ?: el.attr("data-copy").trim().takeIf { it.startsWith("http", true) }
          ?: el.attr("data-km").trim().takeIf { it.startsWith("http", true) }
          ?: el.attr("data-url").ifBlank { null }
          ?: el.attr("data-href").ifBlank { null }
          ?: el.attr("data-link").orEmpty()
        if (rawHref.isBlank()) continue
        val elText = el.text().trim()
        val matches = el.hasAttr("download") ||
          F2MTV_MEDIA_EXT_RE.containsMatchIn(rawHref) ||
          F2MTV_CDN_RE.containsMatchIn(rawHref)
        if (!matches) continue
        val rowContext = (el.closest("li, tr, .dl-row, .item, div")?.text().orEmpty() + " " + elText)
        recordLink(rawHref, rowContext)
      }
    }

    // Layer 4: Safe raw HTML scan fallback (strips <video>...</video> trailers)
    if (downloads.isEmpty()) {
      val noVideoHtml = html
        .replace(Regex("""<video[\s\S]*?</video>""", RegexOption.IGNORE_CASE), " ")
        .replace("\\/", "/")
      Regex("""https?://[^"'\s<>]+\.(?:mkv|mp4|m3u8)(?:\?[^"'\s<>]*)?""", RegexOption.IGNORE_CASE)
        .findAll(noVideoHtml)
        .forEach { m ->
          val found = m.value
          if (!isF2mTrailer(found, "")) {
            recordLink(found, found)
          }
        }
    }

    val hasRequireLogin = doc.selectFirst("a.require-login") != null ||
      html.contains("require-login", ignoreCase = true) ||
      html.contains("ورود / ثبت‌نام")
    val notice = if (downloads.isEmpty() && hasRequireLogin) {
      "لینک‌های دانلود این عنوان در F2MTV ممکن است نیازمند ورود به حساب کاربری در سایت مبدا باشند — برای بررسی صفحه اصلی منبع را باز کنید."
    } else {
      ""
    }

    return AnimeDetailResult(
      siteKey = site.siteKey,
      siteName = site.name,
      url = url,
      title = AnimeSiteHelpers.cleanTitle(title),
      poster = poster,
      description = desc,
      year = AnimeSiteHelpers.extractYear(title),
      rating = AnimeSiteHelpers.cleanValidRating(AnimeSiteHelpers.extractRating(doc.text())),
      genres = genres,
      notice = notice,
      downloads = downloads.sortedWith(compareBy<AnimeDownloadLink> { it.season }.thenBy { it.episode }),
      streams = streams.sortedWith(compareBy<AnimeStreamLink> { it.season }.thenBy { it.episode }),
      seasons = AnimeSiteHelpers.buildSeasonBuckets(downloads, streams),
    )
  }

  // ==================== 5) HexDL (Strict Two-Pass Season/Episode Inheritance) ====================

  private data class RowMeta(val season: Int, val episode: Int, val quality: String)

  private fun parseHexdlDetail(site: AnimeSiteDto, url: String, html: String): AnimeDetailResult {
    val doc = Jsoup.parse(html, url)
    stripChrome(doc)
    val base = site.baseUrl.trimEnd('/')
    val title = extractSafeDetailTitle(doc, url)
    val poster = AnimeSiteHelpers.resolveUrl(base, doc.selectFirst("""meta[property="og:image"]""")?.attr("content"))
    val hexBoxDesc = doc.selectFirst(".hc-desc-box")?.let { el ->
      val clone = el.clone()
      clone.select("button, .hc-read-more, .hc-sheet-more").remove()
      clone.text().trim().trimEnd('…').trim()
    }.orEmpty()
    val hexBoxPDesc = doc.select(".hc-desc-box p")
      .map { p ->
        val clone = p.clone()
        clone.select("button, .hc-read-more, .hc-sheet-more").remove()
        clone.text().trim().trimEnd('…').trim()
      }
      .filter { it.isNotBlank() }
      .joinToString("\n")
    val metaDesc = doc.selectFirst("""meta[property="og:description"], meta[name="description"]""")?.attr("content")?.trim().orEmpty()
    val desc = pickBestDescription(listOf(hexBoxPDesc, hexBoxDesc, metaDesc), title)

    val hexGenreEls = doc.select(""".hc-genres a, .hc-genres-box a, .hc-info-box a[href*="/genre-series/"], .hc-info-box a[href*="/genre-movies/"]""")
      .ifEmpty {
        doc.select("""a[href*="/genre-series/"], a[href*="/genre-movies/"], a[href*="/genre/"]""")
          .filter { it.closest("header, nav, footer, aside, .sidebar, .menu, .hc-mega-menu, [class*=menu], [class*=nav]") == null }
      }
    val genres = hexGenreEls.map { it.text().trim() }.filter { it.length in 2..28 }.distinct().take(10)

    val downloads = mutableListOf<AnimeDownloadLink>()
    val streams = mutableListOf<AnimeStreamLink>()
    val rowMetaMap = HashMap<Element, RowMeta>()
    val maxEpPerSeasonQuality = HashMap<Pair<Int, String>, Int>()
    val seenDl = HashSet<String>()
    val seenSt = HashSet<String>()

    fun nearestAccordionHeaderText(el: Element): String {
      var cur: Element? = el
      var depth = 0
      while (cur != null && depth < 5) {
        var sib = cur.previousElementSibling()
        var steps = 0
        while (sib != null && steps < 4) {
          if (sib.tagName() in setOf("h2", "h3", "h4", "button", "summary") ||
            sib.className().contains("title", true) || sib.className().contains("header", true)
          ) {
            return sib.text()
          }
          sib = sib.previousElementSibling()
          steps++
        }
        cur = cur.parent()
        depth++
      }
      return ""
    }

    // Pass 1: Downloads -> populate rowMetaMap + maxEpPerSeasonQuality (skip trailers)
    for (a in doc.select("a[href]")) {
      val cleanRaw = AnimeSiteHelpers.decodeHtmlEntitiesInUrl(a.attr("href"))
      if (cleanRaw.isBlank() || cleanRaw == "#" || cleanRaw.startsWith("javascript:", true)) continue
      val href = AnimeSiteHelpers.decodeHtmlEntitiesInUrl(AnimeSiteHelpers.resolveUrl(base, cleanRaw))
      if (href.isBlank()) continue
      if (href.contains("/Trailer/", ignoreCase = true) || href.contains("trailer.mp4", ignoreCase = true) || href.contains(".apk", ignoreCase = true)) continue
      val isVideoExt = VIDEO_EXT_RE.containsMatchIn(href)
      val inDownloadBox = a.closest("#download-box, .hexbox, .hc-download-area") != null
      val aText = a.text().trim()
      val isBoxDownload = inDownloadBox && !href.contains("/player/", ignoreCase = true) && (
        a.hasAttr("download") ||
          HEXDL_DOWNLOAD_HOST_RE.containsMatchIn(href) ||
          (aText.contains("دانلود") && RES_1080_720_480_RE.containsMatchIn("$aText ${a.closest("li, tr, .hexbox-row, .hexbox-quality, .hexbox-card")?.text().orEmpty()}"))
        )
      if (!isVideoExt && !isBoxDownload) continue
      if (!seenDl.add(href)) continue

      val row = a.closest("li, tr, .dl-item, .dl-row, .hexbox-row, .hexbox-quality, .hexbox-card, [class*=quality], [class*=dl-], [class*=episode]") ?: a.parent()
      val parentBox = row?.parent()?.takeIf { p ->
        p.select("a[href]").count { VIDEO_EXT_RE.containsMatchIn(AnimeSiteHelpers.decodeHtmlEntitiesInUrl(it.attr("href"))) } <= 2
      }
      val headerCtx = nearestAccordionHeaderText(row ?: a)
      val ctx = "$headerCtx ${row?.text().orEmpty()} $aText $href"
      val season = AnimeSiteHelpers.extractSeason(ctx, fallback = 1)
      val quality = AnimeSiteHelpers.extractQuality(ctx)
      val ep = AnimeSiteHelpers.extractEpisode(ctx, fallback = 0)
      val size = AnimeSiteHelpers.extractSize(a.attr("data-size"))
        .ifBlank { AnimeSiteHelpers.extractSize(a.attr("title")) }
        .ifBlank { AnimeSiteHelpers.extractSize(aText) }
        .ifBlank { AnimeSiteHelpers.extractSize(row?.text().orEmpty()) }
        .ifBlank { AnimeSiteHelpers.extractSize(parentBox?.text().orEmpty()) }
        .ifBlank { AnimeSiteHelpers.extractSize(headerCtx) }
      val subType = when {
        href.contains("variant=dub", ignoreCase = true) || href.contains("h3x.ir/g/d/", ignoreCase = true) -> "دوبله فارسی"
        href.contains("variant=sub", ignoreCase = true) || href.contains("h3x.ir/g/s/", ignoreCase = true) -> "زیرنویس فارسی"
        else -> AnimeSiteHelpers.extractSubType(ctx)
      }

      if (row != null) rowMetaMap[row] = RowMeta(season, ep, quality)
      val sqKey = season to quality
      if (ep > (maxEpPerSeasonQuality[sqKey] ?: 0)) {
        maxEpPerSeasonQuality[sqKey] = ep
      }

      downloads.add(
        AnimeDownloadLink(
          label = "${AnimeSiteHelpers.seasonLabel(season)} • ${AnimeSiteHelpers.episodeLabel(ep)} ($quality)",
          quality = quality,
          size = size,
          subType = subType,
          season = season,
          seasonLabel = AnimeSiteHelpers.seasonLabel(season),
          episode = ep,
          episodeLabel = AnimeSiteHelpers.episodeLabel(ep),
          url = href,
        )
      )
    }

    // Pass 2: Online Stream buttons -> inherit exact season/episode/quality from rowMetaMap or counter
    val sequentialCounter = HashMap<Pair<Int, String>, Int>()
    for (a in doc.select("a[href]")) {
      val text = a.text().trim()
      val cleanRaw = AnimeSiteHelpers.decodeHtmlEntitiesInUrl(a.attr("href"))
      if (cleanRaw.isBlank() || cleanRaw == "#" || cleanRaw.startsWith("javascript:", true)) continue
      val href = AnimeSiteHelpers.decodeHtmlEntitiesInUrl(AnimeSiteHelpers.resolveUrl(base, cleanRaw))
      val looksOnline = text.contains("پخش آنلاین") ||
        text.contains("پخش", ignoreCase = true) ||
        href.contains("play", ignoreCase = true) ||
        href.contains("stream", ignoreCase = true)
      if (!looksOnline || VIDEO_EXT_RE.containsMatchIn(href)) continue
      if (href.isBlank() || href.contains("t.me/") || href.contains(".apk")) continue
      if (!seenSt.add(href)) continue

      val row = a.closest("li, tr, .dl-item, .dl-row, .hexbox-row, .hexbox-quality, .hexbox-card, [class*=quality], [class*=dl-], [class*=episode]") ?: a.parent()
      val inherited = row?.let { rowMetaMap[it] }
      val headerCtx = nearestAccordionHeaderText(row ?: a)
      val ctx = "$headerCtx ${row?.text().orEmpty()} $text $href"

      val season = inherited?.season ?: AnimeSiteHelpers.extractSeason(ctx, fallback = 1)
      val quality = inherited?.quality ?: AnimeSiteHelpers.extractQuality(ctx)
      val parsedEp = inherited?.episode?.takeIf { it > 0 } ?: AnimeSiteHelpers.extractEpisode(ctx, fallback = 0)
      val sqKey = season to quality
      val episode = if (parsedEp > 0) {
        sequentialCounter[sqKey] = maxOf(sequentialCounter[sqKey] ?: 0, parsedEp)
        parsedEp
      } else {
        val next = maxOf(sequentialCounter[sqKey] ?: 0, maxEpPerSeasonQuality[sqKey] ?: 0) + 1
        sequentialCounter[sqKey] = next
        next
      }

      val variantTag = when {
        href.contains("variant=dub", ignoreCase = true) -> " (دوبله فارسی)"
        href.contains("variant=sub", ignoreCase = true) -> " (زیرنویس فارسی)"
        else -> ""
      }
      val sLabel = AnimeSiteHelpers.seasonLabel(season)
      val eLabel = AnimeSiteHelpers.episodeLabel(episode)
      val isHexdlPlayer = href.contains("hexdl.com/player/", ignoreCase = true) ||
        href.contains("/player/", ignoreCase = true)
      streams.add(
        AnimeStreamLink(
          label = "$sLabel • $eLabel — پخش آنلاین ($quality)$variantTag",
          quality = quality,
          season = season,
          seasonLabel = sLabel,
          episode = episode,
          episodeLabel = eLabel,
          thumbnail = poster,
          url = href,
          playerType = if (isHexdlPlayer) "hexdl_external" else "web",
        )
      )
    }

    // Pass 2B: Extract <button data-hex-cinema-player> & #hex-cinema-web-player-config movieChoices
    val configJson = doc.selectFirst("#hex-cinema-web-player-config")?.data()?.trim().orEmpty()
    val configObj = runCatching { if (configJson.startsWith("{")) JSONObject(configJson) else null }.getOrNull()
    val configPostId = configObj?.optInt("postId", 0)?.takeIf { it > 0 }
      ?: doc.selectFirst("[data-hex-access-root][data-post-id]")?.attr("data-post-id")?.toIntOrNull()
      ?: 0

    val configDefaultVariant = configObj?.optJSONObject("movieChoices")
      ?.optString("default_variant")
      ?.trim()
      ?.lowercase()
      ?.takeIf { it in setOf("sub", "dub", "original") }

    for (btn in doc.select("[data-hex-cinema-player]")) {
      val pid = btn.attr("data-post-id").toIntOrNull()
        ?: btn.attr("data-hex-cinema-player").toIntOrNull()
        ?: configPostId
      if (pid <= 0) continue
      val sNum = btn.attr("data-season").toIntOrNull() ?: 0
      val eNum = btn.attr("data-episode").toIntOrNull() ?: 0
      val variant = btn.attr("data-variant").trim().lowercase().takeIf { it in setOf("sub", "dub", "original") }
        ?: configDefaultVariant
        ?: "auto"
      val relId = btn.attr("data-release-id").trim()
      val builtUrl = buildString {
        append("https://hexdl.com/player/").append(pid).append("/?")
        append("season=").append(sNum)
        append("&episode=").append(eNum)
        if (variant != "auto") append("&variant=").append(variant)
        if (relId.isNotBlank()) append("&release_id=").append(android.net.Uri.encode(relId))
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

    val notice =
      if (html.contains("فیلترشکن را خاموش", ignoreCase = true) || html.contains("فیلتر شکن را خاموش", ignoreCase = true)) {
        "برای دانلود و پخش با سرعت بالا از HexDL، لطفاً فیلترشکن خود را خاموش کنید."
      } else ""

    return AnimeDetailResult(
      siteKey = site.siteKey,
      siteName = site.name,
      url = url,
      title = AnimeSiteHelpers.cleanTitle(title),
      poster = poster,
      description = desc,
      year = AnimeSiteHelpers.extractYear(title),
      genres = genres,
      downloads = downloads.sortedWith(compareBy<AnimeDownloadLink> { it.season }.thenBy { it.episode }),
      streams = streams.sortedWith(compareBy<AnimeStreamLink> { it.season }.thenBy { it.episode }),
      seasons = AnimeSiteHelpers.buildSeasonBuckets(downloads, streams),
      notice = notice,
    )
  }

  // ==================== 6) ZardFilm ====================

  private fun parseZardfilmDetail(site: AnimeSiteDto, url: String, html: String): AnimeDetailResult {
    val doc = Jsoup.parse(html, url)
    stripChrome(doc)
    val base = site.baseUrl.trimEnd('/')
    val title = extractSafeDetailTitle(doc, url)
    val poster = AnimeSiteHelpers.resolveUrl(base, doc.selectFirst("""meta[property="og:image"]""")?.attr("content"))
    val metaDesc = doc.selectFirst("""meta[property="og:description"], meta[name="description"]""")?.attr("content")?.trim().orEmpty()
    val bodyDesc = if (metaDesc.isBlank() || isGenericSiteDescription(metaDesc, title)) {
      doc.select(".entry-content p, .story p, .story, .plot, .synopsis")
        .map { it.text().trim() }
        .firstOrNull { it.length >= 20 && !isGenericSiteDescription(it, title) }.orEmpty()
    } else ""
    val desc = pickBestDescription(listOf(metaDesc, bodyDesc), title)
    val genres = doc.select("""a[href*="/genre/"]""")
      .filter { it.closest("header, nav, footer, aside, .sidebar, .menu") == null }
      .map { it.text().trim() }
      .filter { it.isNotBlank() }
      .distinct()
      .take(10)

    val downloads = mutableListOf<AnimeDownloadLink>()
    val streams = mutableListOf<AnimeStreamLink>()
    val seenDl = HashSet<String>()
    val seenSt = HashSet<String>()
    val hasVipMention = doc.text().contains("ویژهٔ مشترکان") || doc.text().contains("خرید اشتراک")

    val badWords = listOf(".apk", "دانلود اپلیکیشن", "خرید اشتراک", "t.me/", "telegram", "instagram")

    for (el in doc.select("a[href], [data-url], [data-href], [data-link], [data-stream]")) {
      val rawUrl = el.attr("href").ifBlank { null }
        ?: el.attr("data-url").ifBlank { null }
        ?: el.attr("data-href").ifBlank { null }
        ?: el.attr("data-link").ifBlank { null }
        ?: el.attr("data-stream")
      val href = AnimeSiteHelpers.resolveUrl(base, rawUrl)
      if (href.isBlank() || href == url || href.startsWith("$url#")) continue
      val elText = el.text().trim()
      if (badWords.any { href.contains(it, true) || elText.contains(it, true) }) continue

      val row = el.closest("li, tr, .dl-row, .dl-item, .download-item, .episode") ?: el.parent()
      val ctx = "${row?.text().orEmpty()} $elText $href"
      val isVideo = VIDEO_EXT_RE.containsMatchIn(href)
      val isPlayLink = elText.contains("پخش آنلاین") || href.contains("playonline", true) || href.contains("watch", true)

      if (isVideo && seenDl.add(href)) {
        val season = AnimeSiteHelpers.extractSeason(ctx, 1)
        val ep = AnimeSiteHelpers.extractEpisode(ctx, 0)
        val quality = AnimeSiteHelpers.extractQuality(ctx)
        val size = AnimeSiteHelpers.extractSize(row?.text().orEmpty())
        downloads.add(
          AnimeDownloadLink(
            label = "${AnimeSiteHelpers.seasonLabel(season)} • ${AnimeSiteHelpers.episodeLabel(ep)} ($quality)",
            quality = quality,
            size = size,
            subType = AnimeSiteHelpers.extractSubType(ctx),
            season = season,
            seasonLabel = AnimeSiteHelpers.seasonLabel(season),
            episode = ep,
            episodeLabel = AnimeSiteHelpers.episodeLabel(ep),
            url = href,
          )
        )
        if (seenSt.add(href)) {
          streams.add(
            AnimeStreamLink(
              label = "${AnimeSiteHelpers.seasonLabel(season)} • ${AnimeSiteHelpers.episodeLabel(ep)} — پخش مستقیم ($quality)",
              quality = quality,
              season = season,
              seasonLabel = AnimeSiteHelpers.seasonLabel(season),
              episode = ep,
              episodeLabel = AnimeSiteHelpers.episodeLabel(ep),
              thumbnail = poster,
              url = href,
              playerType = "video",
            )
          )
        }
      } else if (isPlayLink && seenSt.add(href)) {
        val season = AnimeSiteHelpers.extractSeason(ctx, 1)
        val ep = AnimeSiteHelpers.extractEpisode(ctx, 0)
        val quality = AnimeSiteHelpers.extractQuality(ctx)
        streams.add(
          AnimeStreamLink(
            label = "${AnimeSiteHelpers.seasonLabel(season)} • ${AnimeSiteHelpers.episodeLabel(ep)} — پخش آنلاین",
            quality = quality,
            season = season,
            seasonLabel = AnimeSiteHelpers.seasonLabel(season),
            episode = ep,
            episodeLabel = AnimeSiteHelpers.episodeLabel(ep),
            thumbnail = poster,
            url = href,
            playerType = "web",
          )
        )
      }
    }

    // Script scan fallback when DOM is empty
    if (downloads.isEmpty() && streams.isEmpty()) {
      MP4_IN_HTML_RE.findAll(html).take(20).forEach { m ->
        val found = m.value.replace("\\/", "/")
        if (!found.contains(".apk", true) && seenDl.add(found)) {
          val q = AnimeSiteHelpers.extractQuality(found)
          val s = AnimeSiteHelpers.extractSeason(found, 1)
          val ep = AnimeSiteHelpers.extractEpisode(found, 0)
          downloads.add(
            AnimeDownloadLink(
              label = "${AnimeSiteHelpers.seasonLabel(s)} • ${AnimeSiteHelpers.episodeLabel(ep)} ($q)",
              quality = q,
              season = s,
              seasonLabel = AnimeSiteHelpers.seasonLabel(s),
              episode = ep,
              episodeLabel = AnimeSiteHelpers.episodeLabel(ep),
              url = found,
            )
          )
        }
      }
    }

    val notice = buildString {
      if (hasVipMention) append("بخشی از لینک‌های این صفحه ممکن است ویژهٔ مشترکان سایت باشد. ")
      if (html.contains("ایران") || site.siteKey.equals("zardfilm", true)) {
        append("در صورت خطای دسترسی، فیلترشکن را خاموش کنید.")
      }
    }.trim()

    return AnimeDetailResult(
      siteKey = site.siteKey,
      siteName = site.name,
      url = url,
      title = AnimeSiteHelpers.cleanTitle(title),
      poster = poster,
      description = desc,
      year = AnimeSiteHelpers.extractYear(title),
      rating = AnimeSiteHelpers.extractRating(doc.text()),
      genres = genres,
      downloads = downloads.sortedWith(compareBy<AnimeDownloadLink> { it.season }.thenBy { it.episode }),
      streams = streams.sortedWith(compareBy<AnimeStreamLink> { it.season }.thenBy { it.episode }),
      seasons = AnimeSiteHelpers.buildSeasonBuckets(downloads, streams),
      notice = notice,
    )
  }

  // ==================== 7) AnimeNub ====================

  private fun parseAnimenubDetail(site: AnimeSiteDto, url: String, html: String): AnimeDetailResult {
    val doc = Jsoup.parse(html, url)
    stripChrome(doc)
    val base = site.baseUrl.trimEnd('/')
    val title = extractSafeDetailTitle(doc, url)
    val rawOg = doc.selectFirst("""meta[property="og:image"]""")?.attr("content")?.trim().orEmpty()
    val poster = if (rawOg.isNotBlank()) {
      AnimeSiteHelpers.resolveUrl(base, rawOg)
    } else {
      val safeImg = doc.select("img.wp-post-image, .post-thumbnail img, article img")
        .firstOrNull { !isInsideExcludedPosterContainer(it) && extractLazyImgSrc(it, base).isNotBlank() }
      extractLazyImgSrc(safeImg, base)
    }
    val storyDesc = doc.select(".post_story p, .post_story, .story p, .synopsis")
      .map { it.text().trim() }
      .firstOrNull { it.length >= 18 }.orEmpty()
    val metaDesc = doc.selectFirst("""meta[property="og:description"], meta[name="description"]""")?.attr("content")?.trim().orEmpty()
    val desc = when {
      storyDesc.isNotBlank() -> storyDesc
      !isGenericSiteDescription(metaDesc, title) -> metaDesc
      else -> ""
    }
    val ownGenres = doc.select(""".post_genre a[href*="/genre/"], .post-header a[href*="/genre/"]""")
    val genreEls = if (ownGenres.isNotEmpty()) ownGenres else {
      doc.select("""a[href*="/genre/"]""").filter {
        it.closest("header, nav, footer, aside, .sidebar, .menu") == null
      }
    }
    val genres = genreEls.map { it.text().trim() }.filter { it.isNotBlank() }.distinct().take(10)

    val downloads = mutableListOf<AnimeDownloadLink>()
    val streams = mutableListOf<AnimeStreamLink>()
    val seenDl = HashSet<String>()
    val seenSt = HashSet<String>()
    val playOnlineId = PLAYONLINE_ID_RE.find(html)?.groupValues?.get(1).orEmpty()

    for (a in doc.select("a[href]")) {
      val href = AnimeSiteHelpers.resolveUrl(base, a.attr("href"))
      if (href.contains("/playonline", ignoreCase = true)) {
        // Ignore broken /playonline?id=XXX&row=1 links without valid ep >= 1
        val hasRow = PARAM_ROW_RE.containsMatchIn(href)
        val hasEpParam = PARAM_EP_RE.find(href)?.groupValues?.get(1)?.toIntOrNull()
        if (hasRow && hasEpParam == null) continue
        val season = PARAM_SEASON_RE.find(href)?.groupValues?.get(1)?.toIntOrNull()
          ?: AnimeSiteHelpers.extractSeason(a.text(), 1)
        val ep = hasEpParam ?: AnimeSiteHelpers.extractEpisode(a.text(), 0)
        if (ep <= 0) continue
        if (!seenSt.add(href)) continue
        val sLabel = AnimeSiteHelpers.seasonLabel(season)
        val eLabel = AnimeSiteHelpers.episodeLabel(ep)
        streams.add(
          AnimeStreamLink(
            label = "$sLabel • $eLabel — پخش آنلاین",
            quality = "پخش آنلاین",
            season = season,
            seasonLabel = sLabel,
            episode = ep,
            episodeLabel = eLabel,
            thumbnail = poster,
            url = href,
            playerType = "animenub_play",
          )
        )
      } else if ((href.contains("gamenub.ir", ignoreCase = true) || VIDEO_EXT_RE.containsMatchIn(href)) && seenDl.add(href)) {
        val row = a.closest("li, tr, .dl-item, .dl-row") ?: a.parent()
        val decodedHref = runCatching { URLDecoder.decode(href, "UTF-8") }.getOrDefault(href)
        val ctx = "$decodedHref ${row?.text().orEmpty()} ${a.text()}"
        val season = AnimeSiteHelpers.extractSeason(ctx, 1)
        val ep = AnimeSiteHelpers.extractEpisode(decodedHref, fallback = AnimeSiteHelpers.extractEpisode(ctx, 0))
        val quality = AnimeSiteHelpers.extractQuality(ctx)
        val size = AnimeSiteHelpers.extractSize(row?.text().orEmpty())
        downloads.add(
          AnimeDownloadLink(
            label = "${AnimeSiteHelpers.seasonLabel(season)} • ${AnimeSiteHelpers.episodeLabel(ep)} ($quality)",
            quality = quality,
            size = size,
            subType = AnimeSiteHelpers.extractSubType(ctx),
            season = season,
            seasonLabel = AnimeSiteHelpers.seasonLabel(season),
            episode = ep,
            episodeLabel = AnimeSiteHelpers.episodeLabel(ep),
            url = href,
          )
        )
      }
    }

    // Auto-attach per-episode /playonline streams when playonline?id={ID} exists and valid episode downloads were found
    if (playOnlineId.isNotBlank() && downloads.any { it.url.contains(".mkv", ignoreCase = true) || it.url.contains("gamenub.ir", ignoreCase = true) }) {
      val existingEpKeys = streams.map { it.season to it.episode }.toHashSet()
      for (dl in downloads) {
        if (dl.episode <= 0) continue
        val epKey = dl.season to dl.episode
        if (epKey in existingEpKeys) continue
        val stUrl = "$base/playonline?id=$playOnlineId&season=${dl.season}&ep=${dl.episode}"
        if (seenSt.add(stUrl)) {
          existingEpKeys.add(epKey)
          streams.add(
            AnimeStreamLink(
              label = "${dl.seasonLabel} • ${dl.episodeLabel} — پخش آنلاین",
              quality = "پخش آنلاین",
              season = dl.season,
              seasonLabel = dl.seasonLabel,
              episode = dl.episode,
              episodeLabel = dl.episodeLabel,
              thumbnail = poster,
              url = stUrl,
              playerType = "animenub_play",
            )
          )
        }
      }
    }

    return AnimeDetailResult(
      siteKey = site.siteKey,
      siteName = site.name,
      url = url,
      title = AnimeSiteHelpers.cleanTitle(title),
      poster = poster,
      description = desc,
      year = AnimeSiteHelpers.extractYear(title),
      rating = AnimeSiteHelpers.cleanValidRating(AnimeSiteHelpers.extractRating(doc.text())),
      genres = genres,
      downloads = downloads.sortedWith(compareBy<AnimeDownloadLink> { it.season }.thenBy { it.episode }),
      streams = streams.sortedWith(compareBy<AnimeStreamLink> { it.season }.thenBy { it.episode }),
      seasons = AnimeSiteHelpers.buildSeasonBuckets(downloads, streams),
    )
  }

  // ==================== Shared WP-JSON REST Parser (HexDL, ZardFilm) ====================

  internal fun parseWpJsonList(
    site: AnimeSiteDto,
    jsonText: String,
    page: Int,
  ): AnimeListResult {
    val base = site.baseUrl.trimEnd('/')
    val items = mutableListOf<AnimeCardItem>()
    val seen = LinkedHashSet<String>()
    val trimmed = jsonText.trim()
    val arr: JSONArray? = runCatching {
      if (trimmed.startsWith("[")) JSONArray(trimmed)
      else JSONObject(trimmed).optJSONArray("posts") ?: JSONObject(trimmed).optJSONArray("data")
    }.getOrNull()

    if (arr != null) {
      for (i in 0 until arr.length()) {
        val post = arr.optJSONObject(i) ?: continue
        val link = AnimeSiteHelpers.resolveUrl(base, cleanJsonStr(post, "link"))
        if (site.siteKey.equals("animenub", ignoreCase = true) && AnimeSiteHelpers.isBlockedAnimenubUrl(link)) continue
        if (link.isBlank() || !seen.add(link)) continue

        val renderedTitle = post.optJSONObject("title")?.optString("rendered").orEmpty()
        val unescapedTitle = Parser.unescapeEntities(renderedTitle, false)
        val cleanedTitle = AnimeSiteHelpers.cleanTitle(unescapedTitle)
        if (cleanedTitle.length < 2) continue

        val embedded = post.optJSONObject("_embedded")
        val featuredUrl = embedded?.optJSONArray("wp:featuredmedia")
          ?.optJSONObject(0)
          ?.let { cleanJsonStr(it, "source_url") }
          .orEmpty()
        val yoastPoster = post.optJSONObject("yoast_head_json")
          ?.optJSONArray("og_image")
          ?.optJSONObject(0)
          ?.let { cleanJsonStr(it, "url") }
          .orEmpty()
        val poster = AnimeSiteHelpers.resolveUrl(base, featuredUrl.ifBlank { yoastPoster })

        val excerptHtml = post.optJSONObject("excerpt")?.optString("rendered").orEmpty()
        val excerptText = if (excerptHtml.isNotBlank()) Jsoup.parse(excerptHtml).text().trim() else ""

        val genres = mutableListOf<String>()
        val termsArr = embedded?.optJSONArray("wp:term")
        if (termsArr != null) {
          for (tIdx in 0 until termsArr.length()) {
            val group = termsArr.optJSONArray(tIdx) ?: continue
            for (gIdx in 0 until group.length()) {
              val termObj = group.optJSONObject(gIdx) ?: continue
              val tName = cleanJsonStr(termObj, "name")
              if (tName.length in 2..28 && tName !in genres) genres.add(tName)
            }
          }
        }

        items.add(
          AnimeCardItem(
            siteKey = site.siteKey,
            siteName = site.name,
            title = cleanedTitle,
            url = link,
            poster = poster,
            year = AnimeSiteHelpers.extractYear(unescapedTitle.ifBlank { excerptText }),
            rating = AnimeSiteHelpers.cleanValidRating(AnimeSiteHelpers.extractRating(excerptText)),
            badge = AnimeSiteHelpers.extractSubType("$unescapedTitle $excerptText"),
            meta = excerptText.take(90),
            genres = genres.take(6),
          )
        )
      }
    }
    val hasNext = items.size >= 18
    return AnimeListResult(items = items, page = page, hasNext = hasNext)
  }

  // ==================== Generic WP List Parser (HexDL, ZardFilm HTML, AnimeNub) ====================

  private fun parseGenericWpList(
    site: AnimeSiteDto,
    html: String,
    page: Int,
    isSearch: Boolean,
    preferPathSegment: String?,
  ): AnimeListResult {
    val doc = Jsoup.parse(html, site.baseUrl)
    val base = site.baseUrl.trimEnd('/')
    val items = mutableListOf<AnimeCardItem>()
    val seen = LinkedHashSet<String>()
    val skipSegments = listOf("/genre", "/category", "/tag", "/page/", "/login", "/register", "/contact", "/about", "/dmca", "/playonline", "/feed/", "/anime/feed", "/manga", "/manhwa", "/manhua", "/comic", "/comics", "/novel", "/webtoon", "#")
    val skipTitles = setOf("انیمکس", "خانه")

    val cards = doc.select("article, .post, .item, .movie-item, .anime-card, .card, .entry, [class*=anime-item]")
      .filter { card -> card.getElementsByTag("article").none { it !== card } }
    for (card in cards) {
      val anchors = card.select("a[href]")
      val distinctContentHrefs = anchors.mapNotNull { a ->
        val h = AnimeSiteHelpers.resolveUrl(base, a.attr("href"))
        if (h.isBlank() || h == base || h == "$base/" || skipSegments.any { h.lowercase().contains(it) }) null else h
      }.distinct()

      val link =
        if (preferPathSegment != null) {
          anchors.firstOrNull { a ->
            val h = a.attr("href").lowercase()
            h.contains(preferPathSegment, ignoreCase = true) && skipSegments.none { h.contains(it) }
          }
        } else {
          anchors.firstOrNull { a ->
            val h = a.attr("href").lowercase()
            h.isNotBlank() && skipSegments.none { h.contains(it) }
          }
        } ?: continue
      val href = AnimeSiteHelpers.resolveUrl(base, link.attr("href"))
      if (href.isBlank() || href == base || href == "$base/") continue
      if (skipSegments.any { href.lowercase().contains(it) }) continue
      if (site.siteKey.equals("animenub", ignoreCase = true) && AnimeSiteHelpers.isBlockedAnimenubUrl(href)) continue
      if (!seen.add(href)) continue

      // Shared-parent guard: if card contains > 1 distinct content link, scope strictly to `link`
      val scopeEl = if (distinctContentHrefs.size > 1) link else card
      val img = scopeEl.selectFirst("img")
      val poster = extractLazyImgSrc(img, base)

      val rawTitle = scopeEl.selectFirst("h2, h3, .title")?.text()?.trim()?.ifBlank { null }
        ?: img?.attr("alt")?.trim()?.ifBlank { null }
        ?: scopeEl.selectFirst("h1, h4")?.text()?.trim()?.ifBlank { null }
        ?: link.attr("title").trim()
      if (rawTitle.length < 2) continue
      val cleanedTitle = AnimeSiteHelpers.cleanTitle(rawTitle)
      if (cleanedTitle in skipTitles) continue

      val text = scopeEl.text()
      items.add(
        AnimeCardItem(
          siteKey = site.siteKey,
          siteName = site.name,
          title = cleanedTitle,
          url = href,
          poster = poster,
          year = AnimeSiteHelpers.extractYear(text),
          rating = AnimeSiteHelpers.cleanValidRating(AnimeSiteHelpers.extractRating(text)),
          badge = AnimeSiteHelpers.extractSubType(text),
        )
      )
    }

    val hasNext =
      doc.selectFirst("""a.next, a[rel=next], a[href*="page/${page + 1}"], a[href*="page=${page + 1}"]""") != null ||
        (!isSearch && items.size >= 10)
    return AnimeListResult(items = items, page = page, hasNext = hasNext)
  }

  private fun stripChrome(doc: Document) {
    // CRITICAL: NEVER delete <header> inside <article> or <main> (single posts put <h1>, cover image, and genres there!)
    doc.select(
      "body > header, header.site-header, header#masthead, header[role=banner], " +
        "nav, footer, aside, .sidebar, .related, .related-posts, .similar, " +
        ".comments, #comments, .mobdropdown-container, script[src], style"
    ).remove()
  }
}
