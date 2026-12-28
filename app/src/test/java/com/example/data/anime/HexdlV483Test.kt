package com.example.data.anime

import com.example.data.local.DownloadPreferences
import com.example.data.media.GapfilmMediaResolver
import com.example.data.model.AnimeSiteDto
import com.example.util.CardinalNetworkType
import com.example.util.NetworkPolicyHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HexdlV483Test {

  private val hexdlSite = AnimeSiteDto(siteKey = "hexdl", name = "HexDL", baseUrl = "https://hexdl.com")

  @Test
  fun `gapfilm resolver parses series h3x redirect url`() {
    val spec = GapfilmMediaResolver.parseSpecFromUrlOrHtml("https://h3x.ir/g/d/23587/3/23/4.mp4")
    assertNotNull(spec)
    assertEquals(23587, spec!!.contentId)
    assertEquals(3, spec.season)
    assertEquals(23, spec.episode)
    assertEquals(4, spec.quality)
    assertEquals("mp4", spec.format)
  }

  @Test
  fun `gapfilm resolver parses gapfilm download url with query params`() {
    val spec = GapfilmMediaResolver.parseSpecFromUrlOrHtml(
      "https://www.gapfilm.ir/download/HEXDL/23587?season=3&episode=23&format=mp4&quality=4"
    )
    assertNotNull(spec)
    assertEquals(23587, spec!!.contentId)
    assertEquals(3, spec.season)
    assertEquals(23, spec.episode)
    assertEquals(4, spec.quality)
    assertEquals("mp4", spec.format)
  }

  @Test
  fun `gapfilm resolver falls back to next data json in html`() {
    val html = """
      <!doctype html>
      <html>
      <head>
        <script id="__NEXT_DATA__" type="application/json">
          {"query":{"contentId":"55412","season":"2","episode":"7","quality":"3","format":"mkv"}}
        </script>
      </head>
      <body></body>
      </html>
    """.trimIndent()
    val spec = GapfilmMediaResolver.parseSpecFromUrlOrHtml("https://gapfilm.ir/download/unknown", html)
    assertNotNull(spec)
    assertEquals(55412, spec!!.contentId)
    assertEquals(2, spec.season)
    assertEquals(7, spec.episode)
    assertEquals(3, spec.quality)
    assertEquals("mkv", spec.format)
  }

  @Test
  fun `hexdl unlock parser handles wp_send_json_success data wrapper and detail extracts size and quality`() {
    val json = """
      {
        "success": true,
        "data": {
          "allowed": true,
          "hero_html": "",
          "download_html": "<div class=\"hexbox\"><a href=\"https://h3x.ir/s7/series/Test.S01E01.720p.mkv\">دانلود 720p (280 مگابایت)</a></div>"
        }
      }
    """.trimIndent()

    val unlockedHtml = OnDeviceAnimeEngine.parseHexdlUnlockHtml(json)
    assertTrue("Expected unlocked download link", unlockedHtml.contains("https://h3x.ir/s7/series/Test.S01E01.720p.mkv"))

    val pageHtml = """
      <!doctype html>
      <html>
      <head><title>Test Anime</title></head>
      <body>
        <h1>Test Anime</h1>
        $unlockedHtml
      </body>
      </html>
    """.trimIndent()

    val detail = OnDeviceAnimeParsers.parseDetail(hexdlSite, "https://hexdl.com/anime/test/", pageHtml)
    assertTrue("Expected at least one download link", detail.downloads.isNotEmpty())
    val dl = detail.downloads.first()
    assertEquals("https://h3x.ir/s7/series/Test.S01E01.720p.mkv", dl.url)
    assertTrue("Expected quality 720p, got ${dl.quality}", dl.quality.contains("720"))
    assertTrue("Expected size 280 MB, got ${dl.size}", dl.size.contains("280"))
  }

  @Test
  fun `hexdl movie parser extracts movieChoices and data-hex-cinema-player`() {
    val html = """
      <!doctype html>
      <html>
      <head><title>Test Movie</title></head>
      <body>
        <h1>Test Movie</h1>
        <button data-hex-cinema-player="140801" data-season="0" data-episode="0">پخش آنلاین</button>
        <script id="hex-cinema-web-player-config" type="application/json">
          {
            "postId": 140801,
            "movieChoices": {
              "default_variant": "sub",
              "available_variants": ["sub"]
            }
          }
        </script>
      </body>
      </html>
    """.trimIndent()

    val detail = OnDeviceAnimeParsers.parseDetail(hexdlSite, "https://hexdl.com/movie/test-movie/", html)
    val playerStream = detail.streams.firstOrNull { it.playerType == "hexdl_external" }
    assertNotNull("Expected hexdl_external stream", playerStream)
    assertEquals(
      "https://hexdl.com/player/140801/?season=0&episode=0&variant=sub",
      playerStream!!.url,
    )
  }

  @Test
  fun `safeVideoFileExtension handles extensionless redirect urls and query params`() {
    assertEquals("mp4", AnimeSiteHelpers.safeVideoFileExtension("https://h3x.ir/dl/12345"))
    assertEquals("mkv", AnimeSiteHelpers.safeVideoFileExtension("https://h3x.ir/s7/test.mkv?token=1"))
    assertEquals("mp4", AnimeSiteHelpers.safeVideoFileExtension("https://example.com/file.html", fallback = "mp4"))
  }

  @Test
  fun `network policy strictly blocks auto download on mobile when disabled`() {
    val prefs = DownloadPreferences(
      autoDownloadImagesWifi = true,
      autoDownloadVoiceWifi = true,
      autoDownloadMobileData = false,
      autoDownloadMaxMb = 5,
      autoPlayGifs = true,
    )
    // Mobile data OFF must block images, voice, and prefetch even when Wi-Fi toggles are ON
    assertFalse(NetworkPolicyHelper.shouldAutoDownloadImage(prefs, CardinalNetworkType.MOBILE, 100_000L))
    assertFalse(NetworkPolicyHelper.shouldAutoDownloadVoice(prefs, CardinalNetworkType.MOBILE, 100_000L))
    assertFalse(NetworkPolicyHelper.shouldPrefetchMedia(prefs, CardinalNetworkType.MOBILE))

    // Offline must always block
    assertFalse(NetworkPolicyHelper.shouldAutoDownloadImage(prefs, CardinalNetworkType.OFFLINE, 100_000L))
    assertFalse(NetworkPolicyHelper.shouldAutoDownloadVoice(prefs, CardinalNetworkType.OFFLINE, 100_000L))
    assertFalse(NetworkPolicyHelper.shouldPrefetchMedia(prefs, CardinalNetworkType.OFFLINE))

    // Wi-Fi within max MB limit must allow
    assertTrue(NetworkPolicyHelper.shouldAutoDownloadImage(prefs, CardinalNetworkType.WIFI, 2L * 1024L * 1024L))
    assertTrue(NetworkPolicyHelper.shouldAutoDownloadVoice(prefs, CardinalNetworkType.WIFI, 2L * 1024L * 1024L))
    assertTrue(NetworkPolicyHelper.shouldPrefetchMedia(prefs, CardinalNetworkType.WIFI))

    // Exceeding autoDownloadMaxMb must block even on Wi-Fi
    assertFalse(NetworkPolicyHelper.shouldAutoDownloadImage(prefs, CardinalNetworkType.WIFI, 6L * 1024L * 1024L))
    assertFalse(NetworkPolicyHelper.shouldAutoDownloadVoice(prefs, CardinalNetworkType.WIFI, 6L * 1024L * 1024L))
    assertFalse(NetworkPolicyHelper.shouldAutoDownloadImage(prefs, CardinalNetworkType.MOBILE, 6L * 1024L * 1024L))

    // Mobile allowed when explicitly enabled and under limit
    val mobileOn = prefs.copy(autoDownloadMobileData = true)
    assertTrue(NetworkPolicyHelper.shouldAutoDownloadImage(mobileOn, CardinalNetworkType.MOBILE, 100_000L))
    assertTrue(NetworkPolicyHelper.shouldAutoDownloadVoice(mobileOn, CardinalNetworkType.MOBILE, 100_000L))
    assertTrue(NetworkPolicyHelper.shouldPrefetchMedia(mobileOn, CardinalNetworkType.MOBILE))
    assertFalse(NetworkPolicyHelper.shouldAutoDownloadImage(mobileOn, CardinalNetworkType.MOBILE, 6L * 1024L * 1024L))
  }
}
