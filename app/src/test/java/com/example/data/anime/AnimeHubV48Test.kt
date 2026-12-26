package com.example.data.anime

import com.example.data.model.AnimeCardItem
import com.example.data.model.AnimeDetailResult
import com.example.data.model.AnimeDownloadLink
import com.example.data.model.AnimeListResult
import com.example.data.model.AnimeSiteDto
import com.example.ui.viewmodel.AnimeHubUiState
import com.example.ui.viewmodel.AnimeHubViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.URLEncoder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AnimeHubV48Test {

  private val animexSite = AnimeSiteDto(siteKey = "animex", name = "Animex", baseUrl = "https://animex.ing")
  private val f2mSite = AnimeSiteDto(siteKey = "f2mtv", name = "F2MTV", baseUrl = "https://www.f2mtv.top")
  private val ninjaSite = AnimeSiteDto(siteKey = "anime_ninja", name = "Anime-Ninja", baseUrl = "https://watch.anime-ninja.org")
  private val hexdlSite = AnimeSiteDto(siteKey = "hexdl", name = "HexDL", baseUrl = "https://hexdl.com")
  private val zardSite = AnimeSiteDto(siteKey = "zardfilm", name = "ZardFilm", baseUrl = "https://zardfilm.in", listPath = "/series/category/anime/")
  private val animenubSite = AnimeSiteDto(siteKey = "animenub", name = "AnimeNub", baseUrl = "https://animenub.ir")

  // 1. Shared Anime Card deep-link resolution & waiting logic
  @Test
  fun `shared card waits while sites are empty before boot finishes and resolves mirror domains`() {
    val waitingState = AnimeHubUiState(isCheckingAccess = false, hasAccess = true, sites = emptyList())
    assertTrue(AnimeHubViewModel.shouldWaitForPendingSharedCard(waitingState, bootFinished = false))
    assertFalse(AnimeHubViewModel.shouldWaitForPendingSharedCard(waitingState, bootFinished = true))

    val checkingState = AnimeHubUiState(isCheckingAccess = true, hasAccess = false, sites = emptyList())
    assertTrue(AnimeHubViewModel.shouldWaitForPendingSharedCard(checkingState, bootFinished = false))

    val resolvedMirror = AnimeHubViewModel.resolveSiteForCard(
      sites = listOf(f2mSite, animexSite),
      siteKey = "",
      url = "https://www.f2mn.top/series/solo-leveling",
      siteName = "F2M Mirror",
    )
    assertEquals("f2mtv", resolvedMirror.siteKey)
    assertEquals("https://www.f2mtv.top", resolvedMirror.baseUrl)

    val synthetic = AnimeHubViewModel.resolveSiteForCard(
      sites = emptyList(),
      siteKey = "",
      url = "https://custom-mirror.example.com/anime/test",
      siteName = "Custom Source",
    )
    assertEquals("https://custom-mirror.example.com", synthetic.baseUrl)
    assertEquals("Custom Source", synthetic.name)
  }

  // 2. Animex dedicated list parser skips nested wrapper article & detail picks img.postimgf
  @Test
  fun `parseAnimexList skips nested wrapper article and parseAnimexDetail ignores related wp-post-image`() {
    val listHtml = """
      <html><body>
        <article id="wrapper-all">
          <a href="https://animex.ing/anime/wrong-outer/">
            <img src="https://animex.ing/wrong-outer.jpg" alt="Wrong Outer" />
          </a>
          <article class="type-anime" id="post-101">
            <a href="https://animex.ing/anime/frieren/">
              <img src="data:image/svg+xml;base64,AAA" data-lazy-src="https://animex.ing/frieren-poster.jpg" alt="Frieren" />
              <h2 class="entry-title">Frieren</h2>
            </a>
            <span class="sjmrate">9.3</span>
            <div class="ghesmatd"><span class="epsse">28 قسمت</span></div>
            <div class="subttt"><span class="epsse">زیرنویس</span></div>
            <a href="https://animex.ing/genrea/fantasy/">فانتزی</a>
          </article>
        </article>
      </body></html>
    """.trimIndent()

    val list = OnDeviceAnimeParsers.parseList(animexSite, listHtml, page = 1, isSearch = false)
    assertEquals(1, list.items.size)
    val item = list.items.first()
    assertEquals("Frieren", item.title)
    assertEquals("https://animex.ing/frieren-poster.jpg", item.poster)
    assertEquals("9.3", item.rating)
    assertTrue(item.badge.contains("28"))

    val detailHtml = """
      <html>
        <head><meta property="og:image" content="https://animex.ing/og-fallback.jpg" /></head>
        <body>
          <h1>Frieren</h1>
          <div class="imgpost">
            <img class="postimgf" data-src="https://animex.ing/frieren-real-cover.jpg" src="data:image/svg+xml;base64,BBB" />
          </div>
          <div class="related-block">
            <article><img class="wp-post-image" src="https://animex.ing/related-wrong.jpg" /></article>
          </div>
        </body>
      </html>
    """.trimIndent()
    val detail = OnDeviceAnimeParsers.parseDetail(animexSite, "https://animex.ing/anime/frieren/", detailHtml)
    assertEquals("https://animex.ing/frieren-real-cover.jpg", detail.poster)
  }

  // 3. Animex supernatural genre slug fix
  @Test
  fun `animex supernatural genre encodes fixed Persian slug`() {
    val url = AnimeSiteHelpers.buildListUrl(animexSite, page = 1, genreKey = "supernatural")
    val expectedEnc = URLEncoder.encode("ماورا-طبیعی", "UTF-8")
    assertTrue("Expected $expectedEnc in $url", url.contains(expectedEnc))
  }

  // 4. F2MTV Dec 2026 #downloads .fdl series JSON tuple, movie DOM, trailer rejection & Anubis guard
  @Test
  fun `f2mtv dec 2026 fdl parses series JSON tuple with v token and rejects trailers`() {
    val seriesHtml = """
      <html><body>
        <h1>Solo Leveling</h1>
        <figure class="entry-cover"><img src="https://www.f2mtv.top/solo-cover.jpg" /></figure>
        <div id="downloads">
          <div class="fdl">
            <script type="application/json">
              {
                "bases": { "b1": "https://bnrhd3fvb374s4bkwzxm54xf.abrtech.top/pnot" },
                "seasons": [{
                  "num": 1,
                  "title": "فصل اول",
                  "qualities": [{
                    "label": "1080p",
                    "encoder": "PSA",
                    "edition": "زیرنویس فارسی چسبیده",
                    "items": [
                      [1, 1, 0, 350, 24, "b1", "/Solo.S01E01.1080p.mkv", 98765],
                      [2, 3, 0, 1280, 48, "b1", "/Solo.S01E02E03.1080p.mkv", 11223],
                      [4, 4, 0, 15, 2, "b1", "/Solo_Trailer.mp4", 555]
                    ]
                  }]
                }]
              }
            </script>
          </div>
        </div>
      </body></html>
    """.trimIndent()

    val detail = OnDeviceAnimeParsers.parseDetail(f2mSite, "https://www.f2mtv.top/series/solo", seriesHtml)
    assertEquals("https://www.f2mtv.top/solo-cover.jpg", detail.poster)
    assertEquals(2, detail.downloads.size)
    assertTrue(detail.downloads.any { it.url.endsWith("/Solo.S01E01.1080p.mkv?v=98765") && it.size == "350 MB" })
    assertTrue(detail.downloads.any { it.url.endsWith("/Solo.S01E02E03.1080p.mkv?v=11223") && it.size == "1.25 GB" && it.episodeLabel.contains("تا") })
    assertFalse(detail.downloads.any { it.url.contains("Trailer", ignoreCase = true) })
  }

  @Test
  fun `f2mtv dec 2026 movie fdl DOM parses links and skips trailers and playit`() {
    val movieHtml = """
      <html><body>
        <h1>Your Name</h1>
        <div id="downloads">
          <div class="fdl">
            <div class="fdl-panel" data-tab="dub">
              <div class="fdl-list">
                <section class="fdl-q">
                  <div class="fdl-qh">1080p BluRay</div>
                  <div class="fdl-q-meta">دوبله فارسی • 1.8 GB</div>
                  <div class="fdl-row">
                    <a class="fdl-btn" href="https://dl1.abrtech.top/movies/YourName.1080p.mkv" download>دانلود</a>
                    <a class="fdl-btn" href="https://www.f2mtv.top/?playit=123">پخش</a>
                    <a class="fdl-btn" href="https://dl1.abrtech.top/trailers/YourName.t.mp4">تریلر</a>
                  </div>
                </section>
              </div>
            </div>
          </div>
        </div>
      </body></html>
    """.trimIndent()

    val detail = OnDeviceAnimeParsers.parseDetail(f2mSite, "https://www.f2mtv.top/movies/your-name", movieHtml)
    assertEquals(1, detail.downloads.size)
    assertEquals("https://dl1.abrtech.top/movies/YourName.1080p.mkv", detail.downloads.first().url)
    assertEquals("1080p", detail.downloads.first().quality)
    assertEquals("دوبله فارسی", detail.downloads.first().subType)
  }

  @Test
  fun `f2mtv anubis challenge returns zero links and challenge notice without false login message`() {
    val anubisHtml = """
      <html><head><title>Just a moment...</title></head>
      <body><div id="anubis_challenge">Checking browser...</div></body></html>
    """.trimIndent()

    val detail = OnDeviceAnimeParsers.parseDetail(f2mSite, "https://www.f2mtv.top/series/test", anubisHtml)
    assertTrue(detail.downloads.isEmpty())
    assertTrue(detail.streams.isEmpty())
    assertTrue(OnDeviceAnimeParsers.isBotChallengeNotice(detail.notice))
    assertFalse(detail.notice.contains("ورود"))
  }

  // 5. Anime-Ninja /api/search JSON parser & guest key token parser
  @Test
  fun `anime-ninja uses api search endpoint and parses JSON and guest key tokens`() {
    val searchUrl = AnimeSiteHelpers.buildSearchUrl(ninjaSite, "naruto", page = 1)
    assertEquals("https://watch.anime-ninja.org/api/search?q=naruto", searchUrl)

    val json = """
      {"data": [{
        "public_id": "abc123",
        "en_slug": "naruto-shippuden",
        "title": "Naruto Shippuden",
        "cover_image": "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/naruto.jpg",
        "episodes": 500,
        "format": "TV"
      }]}
    """.trimIndent()
    val res = OnDeviceAnimeParsers.parseList(ninjaSite, json, page = 1, isSearch = true)
    assertEquals(1, res.items.size)
    val item = res.items.first()
    assertEquals("https://watch.anime-ninja.org/watch/abc123/naruto-shippuden", item.url)
    assertEquals("۵۰۰ قسمت", item.badge)

    val (access, keys) = OnDeviceAnimeEngine.parseNinjaKeyTokensJson(
      """{"playback_access":"preview","keys":["tok_guest_0",null]}"""
    )
    assertEquals("preview", access)
    assertEquals(listOf("tok_guest_0"), keys)

    val uuidMatch = OnDeviceAnimeEngine.NINJA_VOD_UUID_RE.find(
      "https://vod.anime-ninja.com/stream/12345678-1234-1234-1234-1234567890ab/master.m3u8"
    )
    assertEquals("12345678-1234-1234-1234-1234567890ab", uuidMatch?.groupValues?.get(1))
  }

  // 6. HexDL & ZardFilm WP-JSON, listPath, vertical og:image, and cleanTitle typo stripping
  @Test
  fun `hexdl and zardfilm use correct listPath, WP-JSON search, and cleanTitle strips typo prefix`() {
    assertEquals("https://hexdl.com/category/anime/", AnimeSiteHelpers.buildListUrl(hexdlSite, 1, "all"))
    assertEquals("https://zardfilm.in/series/category/anime/", AnimeSiteHelpers.buildListUrl(zardSite, 1, "all"))
    assertTrue(AnimeSiteHelpers.buildSearchUrl(hexdlSite, "one piece", 1).contains("/wp-json/wp/v2/posts?search=one+piece"))
    assertTrue(AnimeSiteHelpers.buildSearchUrl(zardSite, "bleach", 1).contains("categories=46675,48&search=bleach"))

    assertEquals("Naruto: Shippuuden", AnimeSiteHelpers.cleanTitle("دانلود انمیه Naruto: Shippuuden"))
    assertEquals("One Piece", AnimeSiteHelpers.cleanTitle("دانلود One Piece"))
    assertEquals("Attack on Titan’s Final", AnimeSiteHelpers.cleanTitle("دانلود انیمه Attack on Titan&#8217;s Final"))

    val wpJson = """
      [{
        "link": "https://hexdl.com/demon-slayer/",
        "title": {"rendered": "دانلود انیمه Demon Slayer &#8211; 2024"},
        "excerpt": {"rendered": "<p>اکشن و فانتزی</p>"},
        "_embedded": {
          "wp:featuredmedia": [{"source_url": "https://hexdl.com/demon-poster.jpg"}],
          "wp:term": [[{"name": "اکشن"}]]
        }
      }]
    """.trimIndent()
    val parsed = OnDeviceAnimeParsers.parseList(hexdlSite, wpJson, page = 1, isSearch = true)
    assertEquals(1, parsed.items.size)
    assertEquals("Demon Slayer – 2024", parsed.items.first().title)
    assertEquals("https://hexdl.com/demon-poster.jpg", parsed.items.first().poster)
    assertEquals("https://hexdl.com/demon-slayer/", parsed.items.first().url)

    val hexdlDetailHtml = """
      <html>
        <head><meta property="og:image" content="https://hexdl.com/demon-vertical-poster.jpg" /></head>
        <body><h1>Demon Slayer</h1><img src="https://hexdl.com/demon-wallpaper.jpg" /></body>
      </html>
    """.trimIndent()
    val detail = OnDeviceAnimeParsers.parseDetail(hexdlSite, "https://hexdl.com/demon-slayer/", hexdlDetailHtml)
    assertEquals("https://hexdl.com/demon-vertical-poster.jpg", detail.poster)
  }

  // 7. AnimeNub playonline auto-attach
  @Test
  fun `animenub auto-attaches per-episode playonline streams when id and mkv downloads exist`() {
    val html = """
      <html><body>
        <h1>دانلود انمیه Bleach</h1>
        <a href="https://animenub.ir/playonline?id=445">پخش آنلاین</a>
        <li><a href="https://dl.gamenub.ir/Bleach.S01E05.720p.mkv">قسمت 5</a></li>
      </body></html>
    """.trimIndent()
    val detail = OnDeviceAnimeParsers.parseDetail(animenubSite, "https://animenub.ir/bleach", html)
    assertEquals("Bleach", detail.title)
    assertTrue(detail.streams.any { it.url.contains("playonline?id=445&season=1&ep=5") })
  }

  // 8. 2-Tier Disk Cache round-trip, bot-challenge exclusion, and clearCache()
  @Test
  fun `two-tier disk cache round-trips lists and details, skips bot-challenge, and clears cleanly`() {
    val tempDir = File.createTempFile("cardinal_cache_test", "").apply {
      delete()
      mkdirs()
    }
    try {
      OnDeviceAnimeEngine.initDiskCacheDir(tempDir)
      OnDeviceAnimeEngine.clearCache()

      val sampleList = AnimeListResult(
        items = listOf(
          AnimeCardItem(
            siteKey = "animex",
            siteName = "Animex",
            title = "Frieren",
            url = "https://animex.ing/anime/frieren/",
            poster = "https://animex.ing/frieren.jpg",
            rating = "9.3",
          )
        ),
        page = 1,
        hasNext = true,
      )
      OnDeviceAnimeEngine.writeListCacheForTesting("animex|all|1", sampleList)
      assertEquals(1, OnDeviceAnimeEngine.readListCache("animex|all|1")?.items?.size)

      val sampleDetail = AnimeDetailResult(
        siteKey = "f2mtv",
        siteName = "F2MTV",
        url = "https://www.f2mtv.top/series/solo",
        title = "Solo Leveling",
        poster = "https://www.f2mtv.top/solo.jpg",
        downloads = listOf(
          AnimeDownloadLink(
            label = "قسمت ۱",
            quality = "1080p",
            size = "350 MB",
            url = "https://abrtech.top/ep1.mkv?v=123",
          )
        ),
      )
      OnDeviceAnimeEngine.writeDetailCacheForTesting(sampleDetail.url, sampleDetail)
      val cachedDetail = OnDeviceAnimeEngine.readDetailCache(sampleDetail.url)
      assertNotNull(cachedDetail)
      assertEquals("Solo Leveling", cachedDetail?.title)
      assertEquals(1, cachedDetail?.downloads?.size)

      // Bot-challenge detail MUST NOT be cached
      val challengeDetail = sampleDetail.copy(
        url = "https://www.f2mtv.top/series/challenge",
        notice = "سایت F2MTV در این لحظه چالش امنیتی موقت نمایش داد",
      )
      OnDeviceAnimeEngine.writeDetailCacheForTesting(challengeDetail.url, challengeDetail)
      assertNull(OnDeviceAnimeEngine.readDetailCache(challengeDetail.url))

      // clearCache wipes both RAM & Disk
      OnDeviceAnimeEngine.clearCache()
      assertNull(OnDeviceAnimeEngine.readListCache("animex|all|1"))
      assertNull(OnDeviceAnimeEngine.readDetailCache(sampleDetail.url))
      assertTrue(tempDir.listFiles().isNullOrEmpty())
    } finally {
      tempDir.deleteRecursively()
    }
  }

  // ==================== v4.8.1 Hotfix Regression Tests ====================

  @Test
  fun `animex real article header structure preserves title, poster, and only real genres`() {
    val fakeMenuGenres = (1..66).joinToString("") { idx ->
      val label = when (idx) {
        1 -> "آشپزی"
        2 -> "آموزشی"
        else -> "ژانر$idx"
      }
      """<a href="https://animex.ing/genrea/$label/">$label</a>"""
    }
    val realHtml = """
      <html>
        <head>
          <title>دانلود انیمه Toaru Anbu no Item - انیمکس</title>
          <meta property="og:image" content="https://animex.ing/og-wrong.jpg" />
        </head>
        <body>
          <header class="site-header">
            <nav><a href="/">خانه</a></nav>
          </header>
          <div class="mobdropdown-container">
            <div class="row"><div class="column">$fakeMenuGenres</div></div>
          </div>
          <main>
            <article>
              <section class="topinterface">
                <header class="container">
                  <h1 class="singletitle">Toaru Anbu no Item</h1>
                  <img class="postimgf" src="https://animex.ing/toaru-poster.jpg" />
                  <span class="timeradif">
                    <a href="https://animex.ing/genrea/action/">اکشن</a>
                    <a href="https://animex.ing/genrea/sci-fi/">علمی-تخیلی</a>
                    <a href="https://animex.ing/genrea/fantasy/">فانتزی</a>
                    <a href="https://animex.ing/genrea/superpower/">قدرتی</a>
                  </span>
                </header>
              </section>
            </article>
          </main>
        </body>
      </html>
    """.trimIndent()

    val detail = OnDeviceAnimeParsers.parseDetail(
      animexSite,
      "https://animex.ing/anime/toaru-anbu-no-item/",
      realHtml,
    )
    assertEquals("Toaru Anbu no Item", detail.title)
    assertEquals("https://animex.ing/toaru-poster.jpg", detail.poster)
    assertEquals(listOf("اکشن", "علمی-تخیلی", "فانتزی", "قدرتی"), detail.genres)
    assertFalse(detail.genres.contains("آشپزی"))
    assertFalse(detail.genres.contains("آموزشی"))
  }

  @Test
  fun `episode quality and animex directory extraction handle standard anime release filenames`() {
    assertEquals(1, AnimeSiteHelpers.extractEpisode("Toaru Anbu no Item - 01.[SS][1080p][x265][MixFlixTop].mkv"))
    assertEquals(1, AnimeSiteHelpers.extractEpisode("Tensei shitara Ken Deshita - 01-FaL33.[SS][1080][x265][AnimeNub].mkv"))
    assertEquals("1080p", AnimeSiteHelpers.extractQuality("Tensei shitara Ken Deshita - 01-FaL33.[SS][1080][x265][AnimeNub].mkv"))
    assertEquals("720p", AnimeSiteHelpers.extractQuality("/series/720/ep.mkv"))
    assertEquals("Toaru Anbu No Item", AnimeSiteHelpers.titleFromUrlSlug("https://animex.ing/anime/toaru-anbu-no-item/"))

    val dirHtml = """
      <html><body>
        <div>
          <a href="Toaru%20Anbu%20no%20Item%20-%2001.%5BSS%5D%5B1080p%5D%5Bx265%5D%5BMixFlixTop%5D.mkv">
            Toaru Anbu no Item - 01.[SS][1080p][x265][MixFlixTop].mkv 160.60MB
          </a>
        </div>
      </body></html>
    """.trimIndent()
    val files = OnDeviceAnimeParsers.parseAnimexDirectory(
      dirUrl = "https://rdl1.whispersunderthemoon.cloud/?dir=Toaru/1080",
      html = dirHtml,
      fallbackSeason = 1,
      fallbackQuality = "1080p",
    )
    assertEquals(1, files.size)
    val f = files.first()
    assertEquals(1, f.episode)
    assertEquals("160.60 MB", f.size)
    assertEquals("1080p x265", f.quality)
    assertTrue(f.subType.contains("سافت"))
  }

  @Test
  fun `AnimeShareCodec recovers blank title from URL slug instead of returning null`() {
    val brokenPayload =
      """[[CARDINAL_ANIME_CARD_V1]]{"v":1,"site_key":"animex","site_name":"Animex","url":"https://animex.ing/anime/toaru-anbu-no-item/","title":"","poster":"https://animex.ing/p.jpg","genres":[]}[[/CARDINAL_ANIME_CARD_V1]]"""
    val card = AnimeShareCodec.decodeOrNull(brokenPayload)
    assertNotNull(card)
    assertEquals("Toaru Anbu No Item", card?.title)
    assertEquals("https://animex.ing/anime/toaru-anbu-no-item/", card?.url)
  }

  @Test
  fun `f2mtv dec 2026 exact JSON schema uses base and types and prefers og image over slider`() {
    val html = """
      <html>
        <head>
          <meta property="og:image" content="https://www.f2mtv.top/real-og-poster.jpg" />
        </head>
        <body>
          <div class="slider">
            <figure class="entry-cover"><img src="https://www.f2mtv.top/wrong-slider-anime.jpg" /></figure>
          </div>
          <main>
            <h1>Solo Leveling</h1>
            <div id="downloads">
              <div class="fdl">
                <button class="fdl-season" data-season="0">فصل اول</button>
                <button class="fdl-tab" data-type="sub">زیرنویس فارسی چسبیده</button>
                <script type="application/json">
                  {
                    "base": { "0": "https://cdn0.abrtech.top/anm" },
                    "seasons": [
                      {
                        "types": {
                          "sub": [
                            {
                              "q": "1080p",
                              "spec": "x265 10bit",
                              "eps": [
                                [1, 1, 0, 280, 24, 0, "/Solo.S01E01.1080p.mkv", 445566],
                                [2, 2, 0, 12, 1, 0, "/Solo_Trailer.mp4", 999]
                              ]
                            }
                          ]
                        }
                      }
                    ]
                  }
                </script>
              </div>
            </div>
          </main>
        </body>
      </html>
    """.trimIndent()

    val detail = OnDeviceAnimeParsers.parseDetail(f2mSite, "https://www.f2mtv.top/series/solo-leveling", html)
    assertEquals("https://www.f2mtv.top/real-og-poster.jpg", detail.poster)
    assertEquals(1, detail.downloads.size)
    val dl = detail.downloads.first()
    assertEquals("https://cdn0.abrtech.top/anm/Solo.S01E01.1080p.mkv?v=445566", dl.url)
    assertEquals("1080p", dl.quality)
    assertEquals("زیرنویس فارسی چسبیده", dl.subType)
    assertEquals(1, dl.episode)
    assertEquals("280 MB", dl.size)
    assertFalse(detail.downloads.any { it.url.contains("Trailer", true) })
  }

  @Test
  fun `animenub ignores broken row and ep zero links and emits animenub_play for valid episodes`() {
    val html = """
      <html><body>
        <h1>Tensei shitara Ken Deshita</h1>
        <a href="https://animenub.ir/playonline?id=13319&row=1">پخش آنلاین</a>
        <a href="https://animenub.ir/playonline?id=13319&season=1&ep=0">پخش خراب</a>
        <li><a href="https://dl2.gamenub.ir/Tensei%20shitara%20Ken%20Deshita%20-%2001-FaL33.%5BSS%5D%5B1080%5D%5Bx265%5D%5BAnimeNub%5D.mkv">دانلود</a></li>
      </body></html>
    """.trimIndent()

    val detail = OnDeviceAnimeParsers.parseDetail(animenubSite, "https://animenub.ir/tensei-ken", html)
    assertEquals(1, detail.downloads.size)
    assertEquals(1, detail.downloads.first().episode)
    assertEquals("1080p", detail.downloads.first().quality)
    assertEquals(1, detail.streams.size)
    val st = detail.streams.first()
    assertEquals("animenub_play", st.playerType)
    assertEquals("https://animenub.ir/playonline?id=13319&season=1&ep=1", st.url)

    val picked = OnDeviceAnimeEngine.pickBestAnimenubStreamUrl(
      listOf(
        "https://dl2.gamenub.ir/show-01.[1080][x265].mkv",
        "https://dl2.gamenub.ir/show-01.[480].mkv",
      )
    )
    assertEquals("https://dl2.gamenub.ir/show-01.[480].mkv", picked)
  }

  @Test
  fun `anime-ninja uses watch org referer and parses live key-tokens payload`() {
    assertEquals(
      "https://watch.anime-ninja.org/",
      AnimeSiteHelpers.refererForPoster("https://watch.anime-ninja.org/media/p/abc123.webp", ""),
    )
    assertEquals(
      "https://watch.anime-ninja.org",
      OnDeviceAnimeEngine.extractOrigin("https://watch.anime-ninja.org/watch/sp5e8/naruto/1"),
    )
    val (access, keys) = OnDeviceAnimeEngine.parseNinjaKeyTokensJson(
      """{"keys":["k0","k1"],"iphone_hls_token":"iph","iphone_hls_entry":"master.m3u8","playback_access":"preview"}"""
    )
    assertEquals("preview", access)
    assertEquals(listOf("k0", "k1"), keys)
  }

  @Test
  fun `no forbidden internal extraction copy remains in anime UI screens`() {
    val forbidden = listOf("روی گوشی", "روی دستگاه", "فشار روی هاست", "فشار روی سرور", "استخراج روی گوشی", "اینترنت شما")
    val filesToCheck = listOf(
      File("src/main/java/com/example/ui/screens/AnimeHomeScreen.kt"),
      File("src/main/java/com/example/ui/screens/AnimeDetailOverlay.kt"),
      File("app/src/main/java/com/example/ui/screens/AnimeHomeScreen.kt"),
      File("app/src/main/java/com/example/ui/screens/AnimeDetailOverlay.kt"),
    ).filter { it.exists() }
    assertTrue("Expected Anime UI files to exist for copy audit", filesToCheck.isNotEmpty())
    for (file in filesToCheck) {
      val content = file.readText()
      for (phrase in forbidden) {
        assertFalse("Forbidden phrase '$phrase' found in ${file.path}", content.contains(phrase))
      }
    }
  }
}
