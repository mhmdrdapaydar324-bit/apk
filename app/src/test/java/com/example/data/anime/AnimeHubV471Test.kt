package com.example.data.anime

import com.example.data.model.AnimeSiteDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AnimeHubV471Test {

  private val f2mSite = AnimeSiteDto(
    siteKey = "f2mtv",
    name = "F2MTV",
    baseUrl = "https://f2mtv.com",
  )

  @Test
  fun `f2mtv rejects all trailer teaser and require-login links and sets notice when empty`() {
    val html = """
      <html>
        <body>
          <h1>Sample Movie</h1>
          <div class="entry-trailer">
            <a href="https://dl1.abrtech.top/movies/Sample.Official.Trailer.720p.mp4">دانلود تریلر</a>
          </div>
          <video src="https://dl1.abrtech.top/movies/Sample.Teaser.1080p.mp4"></video>
          <div class="download-list">
            <li>
              <a class="require-login" href="https://f2mtv.com/login?episode=0">ورود / ثبت‌نام</a>
              <a href="https://dl1.abrtech.top/movies/Sample.Preview.480p.mp4">پیش‌نمایش</a>
            </li>
          </div>
        </body>
      </html>
    """.trimIndent()

    val detail = OnDeviceAnimeParsers.parseDetail(f2mSite, "https://f2mtv.com/movies/sample", html)
    assertTrue("Expected zero downloads when only trailers/login links exist", detail.downloads.isEmpty())
    assertTrue("Expected zero streams when only trailers/login links exist", detail.streams.isEmpty())
    assertTrue("Expected login notice message", detail.notice.contains("ورود"))
  }

  @Test
  fun `f2mtv parses download-season series with Persian ordinal, onclick, require-login episode hint, bulkcopy, and mka separation`() {
    val html = """
      <html>
        <body>
          <h1>Test Series</h1>
          <div class="download-season">
            <button data-bs-toggle="collapse">فصل دوم</button>
            <div class="download-list dubbed">
              <p class="title">دوبله فارسی</p>
              <li>
                <span>کیفیت</span><span>1080p</span>
                <span>انکودر</span><span>Film2Media</span>
                <span>حجم</span><span>500 MB</span>
                <div class="series-downloaditems">
                  <div class="d-flex">
                    <a class="require-login" href="https://f2mtv.com/play?episode=1">پخش</a>
                    <a href="#" onclick="handleDownloadClick('https://dl2.abrtech.top/s2/ep.mkv')">دانلود</a>
                  </div>
                  <div class="d-flex">
                    <a href="https://dl2.abrtech.top/s2/Test.S02E03.1080p.mka">صوت دوبله قسمت 3</a>
                  </div>
                </div>
              </li>
            </div>
            <div class="download-list hardsub">
              <p class="title">زیرنویس فارسی چسبیده</p>
              <li>
                <span>کیفیت</span><span>720p</span>
                <label class="bulkcopy_series">
                  <textarea>https://dl3.dadenegar.top/s2/Test.S02E01.720p.mp4
https://dl3.dadenegar.top/s2/Test.S02E02.720p.mp4</textarea>
                </label>
              </li>
            </div>
          </div>
        </body>
      </html>
    """.trimIndent()

    val detail = OnDeviceAnimeParsers.parseDetail(f2mSite, "https://f2mtv.com/series/test", html)
    assertEquals(4, detail.downloads.size)
    val onclickDl = detail.downloads.first { it.url.endsWith("ep.mkv") }
    assertEquals(2, onclickDl.season)
    assertEquals(2, onclickDl.episode)
    assertFalse("Should not repeat Film2Media encoder in label", onclickDl.label.contains("Film2Media"))
    assertEquals("دوبله فارسی", onclickDl.subType)

    // .mka audio must be ONLY in downloads, NOT in video streams
    assertTrue(detail.downloads.any { it.url.endsWith(".mka") })
    assertFalse(detail.streams.any { it.url.endsWith(".mka") })

    // bulkcopy textarea lines extracted properly
    assertTrue(detail.downloads.any { it.url.contains("S02E01.720p.mp4") && it.season == 2 && it.episode == 1 })
    assertTrue(detail.downloads.any { it.url.contains("S02E02.720p.mp4") && it.season == 2 && it.episode == 2 })
  }

  @Test
  fun `anime-ninja regex matches both new vod com and legacy vod2 org domains`() {
    val newUrl = "https://vod.anime-ninja.com/stream/abc123/master.m3u8?token=xyz"
    val oldUrl = "https://vod2.anime-ninja.org/stream/abc123/master.m3u8"
    assertTrue(OnDeviceAnimeEngine.NINJA_VOD_M3U8_RE.containsMatchIn(newUrl))
    assertTrue(OnDeviceAnimeEngine.NINJA_VOD_M3U8_RE.containsMatchIn(oldUrl))
  }

  @Test
  fun `posterFallbackChain routes vod anime-ninja com through Photon CDN shards`() {
    val raw = "https://vod.anime-ninja.com/stream/abc/poster.jpg"
    val chain = AnimeSiteHelpers.posterFallbackChain(raw, width = 480)
    assertEquals(4, chain.size)
    assertTrue(chain[0].startsWith("https://i0.wp.com/vod.anime-ninja.com/"))
    assertTrue(chain[1].startsWith("https://i1.wp.com/vod.anime-ninja.com/"))
    assertTrue(chain[2].startsWith("https://i2.wp.com/vod.anime-ninja.com/"))
    assertEquals(raw, chain[3])
  }
}
