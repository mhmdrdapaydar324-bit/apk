package com.example.data.anime

import com.example.data.model.AnimeDetailResult
import com.example.data.model.AnimeDownloadLink
import com.example.data.model.AnimeSiteDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AnimeHubV47Test {

  @Test
  fun `parseDetail for f2mtv extracts download-list and direct links with streams`() {
    val site = AnimeSiteDto(
      siteKey = "f2mtv",
      name = "F2MTV",
      baseUrl = "https://f2mtv.com",
    )
    val html = """
      <html>
        <head><title>Test Series</title></head>
        <body>
          <h1>Test Series</h1>
          <div class="download-list">
            <a href="https://dl1.abrtech.top/series/Test.S01E01.1080p.mkv">قسمت 1 کیفیت 1080p</a>
            <a href="https://dl1.dadenegar.top/series/Test.S01E02.720p.mp4" download>قسمت 2 کیفیت 720p</a>
            <a href="https://cdn.abrtech.top/series/Test.S01E03.1080p.mp4" download>دانلود قسمت 3</a>
          </div>
        </body>
      </html>
    """.trimIndent()

    val detail = OnDeviceAnimeParsers.parseDetail(site, "https://f2mtv.com/test-series/", html)
    assertTrue("Expected at least 3 download links, got ${detail.downloads.size}", detail.downloads.size >= 3)
    assertTrue("Expected stream links generated for direct videos", detail.streams.isNotEmpty())
    assertTrue(detail.downloads.any { it.url.contains("abrtech.top") && it.episode == 1 })
    assertTrue(detail.downloads.any { it.url.contains("dadenegar.top") && it.episode == 2 })
  }

  @Test
  fun `parseDetail for animex decodes real folder name from dir query param`() {
    val site = AnimeSiteDto(
      siteKey = "animex",
      name = "انیمکس",
      baseUrl = "https://animexstream.top",
    )
    val encodedDir = "%2FAnime%2FFrieren%2FS01%2F1080%20x265%2010bit"
    val html = """
      <html>
        <body>
          <h1>Frieren</h1>
          <a href="https://animexstream.top/api/dl?dir=$encodedDir">کیفیت عالی</a>
        </body>
      </html>
    """.trimIndent()

    val detail = OnDeviceAnimeParsers.parseDetail(site, "https://animexstream.top/anime/frieren", html)
    assertTrue("Expected at least 1 directory link", detail.downloads.any { it.isDir })
    val dirLink = detail.downloads.first { it.isDir }
    assertTrue(
      "Expected decoded folder name containing '1080 x265', got '${dirLink.label}'",
      dirLink.label.contains("1080 x265", ignoreCase = true) || dirLink.label.contains("x265", ignoreCase = true),
    )
  }

  @Test
  fun `parseList for animster reads mal_rating fallback and filters null values`() {
    val site = AnimeSiteDto(
      siteKey = "animster",
      name = "انیمستر",
      baseUrl = "https://animster.com",
    )
    val dataPage = """{"props":{"posts":{"data":[{"slug":"valid-anime","title":"Valid Anime","image":"/images/a.jpg","rate":null,"imdb":[],"year":"2024","post_meta":[{"mal_rating":"7.81"}]},{"slug":"null-anime","title":"Null Anime","image":"/images/b.jpg","rate":null,"imdb":[],"year":null,"post_meta":[]}]}}}"""
    val html = """
      <html>
        <body>
          <div id="app" data-page='$dataPage'></div>
        </body>
      </html>
    """.trimIndent()

    val list = OnDeviceAnimeParsers.parseList(site, html, page = 1, isSearch = false)
    assertEquals(2, list.items.size)
    assertEquals("7.81", list.items[0].rating)
    assertEquals("", list.items[1].rating)
    assertEquals("", list.items[1].year)
  }

  @Test
  fun `posterFallbackChain for anime-ninja media proxy keeps native URL first with 5 stages`() {
    val nativeProxy =
      "https://www.anime-ninja.com/media/p/aHR0cHM6Ly9zNC5hbmlsaXN0LmNvL2ZpbGUvYW5pbGlzdGNkbi9tZWRpYS9hbmltZS9jb3Zlci9sYXJnZS9ieDIxLUVMU1l4M3lNUGNLTS5qcGc.webp"
    val chain = AnimeSiteHelpers.posterFallbackChain(nativeProxy, width = 480)
    assertEquals(5, chain.size)
    assertEquals(nativeProxy, chain[0])
    assertTrue(chain[1].startsWith("https://i0.wp.com/s4.anilist.co/"))
    assertTrue(chain[2].startsWith("https://i1.wp.com/s4.anilist.co/"))
    assertTrue(chain[3].startsWith("https://i2.wp.com/s4.anilist.co/"))
    assertEquals(
      "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx21-ELSYx3yMPcKM.jpg",
      chain[4],
    )
    assertEquals(
      "https://watch.anime-ninja.org/",
      AnimeSiteHelpers.refererForPoster(nativeProxy, "https://watch.anime-ninja.org"),
    )
  }

  @Test
  fun `extractQualityGroups groups by quality and sorts by episode ascending`() {
    val detail = AnimeDetailResult(
      siteKey = "test",
      siteName = "Test",
      url = "https://example.com/a",
      title = "Test Anime",
      poster = "",
      downloads = listOf(
        AnimeDownloadLink(label = "E3 1080", quality = "1080p", season = 1, episode = 3, url = "https://cdn.ex/e3_1080.mp4"),
        AnimeDownloadLink(label = "E1 1080", quality = "1080p", season = 1, episode = 1, url = "https://cdn.ex/e1_1080.mp4"),
        AnimeDownloadLink(label = "E2 720", quality = "720p", season = 1, episode = 2, url = "https://cdn.ex/e2_720.mp4"),
        AnimeDownloadLink(label = "E2 1080", quality = "1080p", season = 1, episode = 2, url = "https://cdn.ex/e2_1080.mp4"),
      ),
    )

    val groups = AnimeSiteHelpers.extractQualityGroups(detail, season = 1)
    assertEquals(2, groups.size)
    val g1080 = groups.first { it.quality == "1080p" }
    assertEquals(3, g1080.count)
    assertEquals(
      listOf(
        "https://cdn.ex/e1_1080.mp4",
        "https://cdn.ex/e2_1080.mp4",
        "https://cdn.ex/e3_1080.mp4",
      ),
      g1080.urls,
    )
    val g720 = groups.first { it.quality == "720p" }
    assertEquals(1, g720.count)
  }

  @Test
  fun `AnimeShareCodec encode decodeOrNull and previewLabel round-trip cleanly`() {
    val original = SharedAnimeCard(
      siteKey = "anime_ninja",
      siteName = "انیمه نینجا",
      url = "https://www.anime-ninja.com/anime/one-piece",
      title = "One Piece",
      poster = "https://i0.wp.com/s4.anilist.co/cover.jpg",
      year = "1999",
      rating = "8.9",
      genres = listOf("Action", "Adventure"),
      description = "Story of pirates.",
    )
    val encoded = AnimeShareCodec.encode(original)
    assertTrue(encoded.startsWith(AnimeShareCodec.OPEN_TAG))
    assertTrue(encoded.endsWith(AnimeShareCodec.CLOSE_TAG))

    val decoded = AnimeShareCodec.decodeOrNull(encoded)
    assertNotNull(decoded)
    assertEquals("anime_ninja", decoded!!.siteKey)
    assertEquals("One Piece", decoded.title)
    assertEquals("8.9", decoded.rating)
    assertEquals(listOf("Action", "Adventure"), decoded.genres)
    assertEquals("🎬 انیمه: One Piece", AnimeShareCodec.previewLabel(encoded))

    assertNull(AnimeShareCodec.decodeOrNull("سلام خوبی؟"))
    assertNull(AnimeShareCodec.previewLabel("سلام خوبی؟"))
  }
}
