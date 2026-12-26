package com.example.data.anime

import com.example.data.media.HtmlVideoUrlResolver
import com.example.data.model.AnimeSiteDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AnimeHubV482Test {

  private val animexSite = AnimeSiteDto(siteKey = "animex", name = "Animex", baseUrl = "https://animex.ing")
  private val animenubSite = AnimeSiteDto(siteKey = "animenub", name = "AnimeNub", baseUrl = "https://animenub.ir")
  private val animsterSite = AnimeSiteDto(siteKey = "animster", name = "Animster", baseUrl = "https://animster.ir")
  private val hexdlSite = AnimeSiteDto(siteKey = "hexdl", name = "HexDL", baseUrl = "https://hexdl.com")
  private val ninjaSite = AnimeSiteDto(siteKey = "anime_ninja", name = "Anime-Ninja", baseUrl = "https://watch.anime-ninja.org")

  @Test
  fun `animex deduplicates double-encoded redirects, separates qualities, and emits zero streams`() {
    val html = """
      <!doctype html>
      <html>
      <head>
        <title>Solo Leveling S2</title>
        <meta property="og:image" content="https://animex.ing/poster.jpg" />
      </head>
      <body>
        <article>
          <header>
            <h1>Solo Leveling S2</h1>
            <span class="timeradif"><a href="https://animex.ing/genrea/action/">اکشن</a><a href="https://animex.ing/genrea/fantasy/">فانتزی</a></span>
          </header>
          <div class="contenctpost">داستان سولو لولینگ فصل دوم با ماجراجویی‌های جدید و مبارزات هیجان‌انگیز در سیاه‌چال‌های خطرناک.</div>
          <div class="dlbox">
            <div class="dlheader">فصل 2 - زیرنویس فارسی (1080 x265 و 720 x265 و 480)</div>
            <ul>
              <li class="dlitems">
                <a href="https://dl.animex.ing/index.php?dir=S2%2F1080+x265%2F">کیفیت 1080 x265</a>
              </li>
              <li class="dlitems">
                <a href="https://animexstream.top/api/redirect?url=https%3A%2F%2Fdl.animex.ing%2Findex.php%3Fdir%3DS2%252F1080%2Bx265%252F">کیفیت 1080 x265 (پخش)</a>
              </li>
              <li class="dlitems">
                <a href="https://dl.animex.ing/index.php?dir=S2%2F720+x265%2F">کیفیت 720 x265</a>
              </li>
              <li class="dlitems">
                <a href="https://animexstream.top/api/redirect?url=https%3A%2F%2Fdl.animex.ing%2Findex.php%3Fdir%3DS2%252F720%2Bx265%252F">کیفیت 720 x265 (پخش)</a>
              </li>
              <li class="dlitems">
                <a href="https://dl.animex.ing/index.php?dir=S2%2F480%2F">کیفیت 480</a>
              </li>
              <li class="dlitems">
                <a href="https://animexstream.top/api/redirect?url=https%3A%2F%2Fdl.animex.ing%2Findex.php%3Fdir%3DS2%252F480%252F">کیفیت 480 (پخش)</a>
              </li>
            </ul>
          </div>
        </article>
      </body>
      </html>
    """.trimIndent()

    val detail = OnDeviceAnimeParsers.parseDetail(animexSite, "https://animex.ing/anime/solo-leveling-s2/", html)
    assertEquals(3, detail.downloads.size)
    assertEquals(listOf("1080p x265", "720p x265", "480p"), detail.downloads.map { it.quality })
    assertTrue("Animex must emit zero separate stream links", detail.streams.isEmpty())
    assertTrue(detail.genres.contains("اکشن"))
    assertTrue(detail.description.contains("سولو لولینگ"))
  }

  @Test
  fun `animenub list filters out manga manhwa novel and webtoon entries`() {
    val html = """
      <!doctype html>
      <html>
      <body>
        <article class="post">
          <a href="https://animenub.ir/manga/revenge-of-the-iron-blooded-sword-hound-manhwa/">
            <img src="https://animenub.ir/m1.jpg" alt="Sword Hound Manhwa" />
            <h2>Revenge of the Iron-Blooded Sword Hound</h2>
          </a>
        </article>
        <article class="post">
          <a href="https://animenub.ir/manhwa/solo-max-level-newbie/">
            <img src="https://animenub.ir/m2.jpg" alt="Newbie" />
            <h2>Solo Max-Level Newbie</h2>
          </a>
        </article>
        <article class="post">
          <a href="https://animenub.ir/novel/lord-of-mysteries/">
            <img src="https://animenub.ir/m3.jpg" alt="Novel" />
            <h2>Lord of Mysteries Novel</h2>
          </a>
        </article>
        <article class="post">
          <a href="https://animenub.ir/series/frieren-beyond-journeys-end/">
            <img src="https://animenub.ir/a1.jpg" alt="Frieren" />
            <h2>Frieren: Beyond Journey's End</h2>
          </a>
        </article>
      </body>
      </html>
    """.trimIndent()

    val list = OnDeviceAnimeParsers.parseList(animenubSite, html, page = 1, isSearch = false)
    assertEquals(1, list.items.size)
    assertEquals("https://animenub.ir/series/frieren-beyond-journeys-end/", list.items.first().url)
  }

  @Test
  fun `animster series with null json fields produces zero fake episode zero items`() {
    val inertiaJson = """
      {
        "component": "SingleAnime",
        "props": {
          "posts": {
            "title": "Dandadan",
            "slug": "dandadan",
            "image": "https://cdn.animster.ir/dandadan.jpg",
            "summery": "داستان داندادان درباره دو نوجوان با باورهای متفاوت درباره ارواح و بیگانگان فضایی است.",
            "year": "2024",
            "mal_rate": "8.7",
            "genres": [{"title": "اکشن"}, {"title": "کمدی"}],
            "online_link_1080": null,
            "online_link_720": null,
            "online_link_480": null,
            "online_link_film": null,
            "link": null,
            "serial_dl": [
              {
                "season-name": "فصل 1",
                "dl-links": [
                  {
                    "episode": "1",
                    "online_link_1080": null,
                    "online_link_720": null,
                    "online_link_480": null,
                    "online_link_serial": null,
                    "quality": [
                      {"quality-name": "720p", "quality-dl-link": "https://dl.animster.ir/dandadan_01_720p.mkv", "serial_size": "180 MB"}
                    ]
                  },
                  {
                    "episode": "2",
                    "online_link_1080": null,
                    "online_link_720": null,
                    "online_link_480": null,
                    "online_link_serial": null,
                    "quality": [
                      {"quality-name": "1080p", "quality-dl-link": "https://dl.animster.ir/dandadan_02_1080p.mkv", "serial_size": "320 MB"}
                    ]
                  }
                ]
              }
            ],
            "film_dl": [
              {
                "quality-name": "1080p",
                "quality-dl-link": null,
                "link": null
              }
            ]
          }
        }
      }
    """.trimIndent().replace("\"", "&quot;")
    val html = """<!doctype html><html><body><div id="app" data-page="$inertiaJson"></div></body></html>"""

    val detail = OnDeviceAnimeParsers.parseDetail(animsterSite, "https://animster.ir/anime/dandadan", html)
    assertTrue("No fake episode 0 downloads expected", detail.downloads.none { it.episode == 0 })
    assertTrue("No fake episode 0 streams expected", detail.streams.none { it.episode == 0 })
    assertEquals("Expected episode 1 & 2 downloads", 2, detail.downloads.size)
  }

  @Test
  fun `hexdl extracts genres, description, persian sizes, and decodes html entities in urls`() {
    val html = """
      <!doctype html>
      <html>
      <head>
        <title>Test HexDL Anime</title>
        <meta property="og:description" content="دانلود از هکس دی ال" />
      </head>
      <body>
        <nav class="hc-mega-menu">
          <a href="https://hexdl.com/genre-series/horror/">ترسناک منو</a>
        </nav>
        <h1>Attack on Titan</h1>
        <div class="hc-genres">
          <a href="https://hexdl.com/genre-series/action/">اکشن</a>
          <a href="https://hexdl.com/genre-series/drama/">درام</a>
        </div>
        <div class="hc-desc-box">
          <p>بشریت درون دیوارهای عظیم زندگی می‌کند تا از تایتان‌های غول‌پیکر در امان بماند و ارن برای آزادی می‌جنگد.</p>
          <button class="hc-read-more">ادامه مطلب</button>
        </div>
        <div id="download-box" class="hexbox">
          <div class="hexbox-row">
            <span>فصل 1 قسمت 1 کیفیت 720p حجم ۲۵۰ مگابایت</span>
            <a href="https://dl.hexdl.com/aot-s01e01-720p.mkv?a=1&#038;b=2">دانلود مستقیم</a>
            <a href="https://hexdl.com/player/12345/?season=1&#038;episode=1&#038;variant=sub">پخش آنلاین</a>
          </div>
          <div class="hexbox-row">
            <span>فصل 1 قسمت 2 کیفیت 1080p حجم ۱٫۲ گیگابایت</span>
            <a href="https://dl.hexdl.com/aot-s01e02-1080p.mkv?a=3&#038;b=4">دانلود مستقیم</a>
          </div>
        </div>
      </body>
      </html>
    """.trimIndent()

    val detail = OnDeviceAnimeParsers.parseDetail(hexdlSite, "https://hexdl.com/series/attack-on-titan/", html)
    assertTrue(detail.genres.contains("اکشن"))
    assertTrue(detail.genres.contains("درام"))
    assertFalse("Nav mega menu genre must not leak", detail.genres.contains("ترسناک منو"))
    assertTrue(detail.description.contains("تایتان‌های غول‌پیکر"))
    assertEquals(2, detail.downloads.size)
    assertFalse("HTML entity must be decoded", detail.downloads.any { it.url.contains("&#038;") })
    assertTrue("Persian MB size parsed", detail.downloads.any { it.size == "250 MB" })
    assertTrue("Persian decimal GB size parsed", detail.downloads.any { it.size == "1.2 GB" })
    assertFalse("Player URL must decode HTML entities", detail.streams.any { it.url.contains("&#038;") })
  }

  @Test
  fun `anime ninja reads button arc-genre badges`() {
    val html = """
      <!doctype html>
      <html>
      <head><title>Ninja Test</title></head>
      <body>
        <nav><button class="arc-genre">ترند</button></nav>
        <h1>Jujutsu Kaisen</h1>
        <div class="arc-genre-list">
          <button class="arc-genre">اکشن</button>
          <button class="arc-genre">ماوراءطبیعی</button>
        </div>
        <div class="arc-panel">
          <article>
            <p>یوجی ایتادوری پس از بلعیدن یک شیء نفرین‌شده وارد دنیای جادوگران جوجوتسو می‌شود و با خطرات بزرگی روبرو می‌گردد.</p>
          </article>
        </div>
      </body>
      </html>
    """.trimIndent()

    val detail = OnDeviceAnimeParsers.parseDetail(ninjaSite, "https://watch.anime-ninja.org/anime/jjk", html)
    assertTrue(detail.genres.contains("اکشن"))
    assertTrue(detail.genres.contains("ماوراءطبیعی"))
    assertFalse(detail.genres.contains("ترند"))
    assertTrue(detail.description.contains("یوجی ایتادوری"))
  }

  @Test
  fun `animenub detail isolates post_story and post_genre from nav menu genres`() {
    val menuLinks = (1..30).joinToString("") { """<a href="https://animenub.ir/genre/menu-$it/">منو-$it</a>""" }
    val html = """
      <!doctype html>
      <html>
      <head>
        <title>One Piece</title>
        <meta property="og:description" content="دانلود انیمه از انیمه ناب" />
      </head>
      <body>
        <nav class="main-menu">$menuLinks</nav>
        <h1>One Piece</h1>
        <div class="post_genre">
          <a href="https://animenub.ir/genre/adventure/">ماجراجویی</a>
          <a href="https://animenub.ir/genre/action/">اکشن</a>
        </div>
        <div class="post_story">مانکی دی لوفی برای یافتن گنج افسانه‌ای وان پیس و تبدیل شدن به پادشاه دزدان دریایی به دریا می‌زند.</div>
      </body>
      </html>
    """.trimIndent()

    val detail = OnDeviceAnimeParsers.parseDetail(animenubSite, "https://animenub.ir/series/one-piece/", html)
    assertEquals(listOf("ماجراجویی", "اکشن"), detail.genres)
    assertTrue(detail.description.contains("لوفی"))
  }

  @Test
  fun `html video url resolver handles meta refresh, js redirect, download anchor and blocks apk or login`() {
    val metaHtml = """<html><head><meta http-equiv="refresh" content="0;url=https://cdn.example.com/ep1.mkv" /></head></html>"""
    assertEquals("https://cdn.example.com/ep1.mkv", HtmlVideoUrlResolver.extractDirectVideoUrl(metaHtml, "https://hexdl.com/dl/1"))

    val jsHtml = """<html><script>window.location.href = "https://dl2.hexdl.com/file/ep2.mp4";</script></html>"""
    assertEquals("https://dl2.hexdl.com/file/ep2.mp4", HtmlVideoUrlResolver.extractDirectVideoUrl(jsHtml, "https://hexdl.com/dl/2"))

    val anchorHtml = """<html><body><a download href="https://dl3.hexdl.com/ep3.mkv">Download</a></body></html>"""
    assertEquals("https://dl3.hexdl.com/ep3.mkv", HtmlVideoUrlResolver.extractDirectVideoUrl(anchorHtml, "https://hexdl.com/dl/3"))

    val apkHtml = """<html><head><meta http-equiv="refresh" content="0;url=https://evil.example.com/app.apk" /></head></html>"""
    assertNull(HtmlVideoUrlResolver.extractDirectVideoUrl(apkHtml, "https://hexdl.com/dl/4"))

    val loginHtml = """<html><script>window.location.replace("https://hexdl.com/login/");</script></html>"""
    assertNull(HtmlVideoUrlResolver.extractDirectVideoUrl(loginHtml, "https://hexdl.com/dl/5"))
  }
}
