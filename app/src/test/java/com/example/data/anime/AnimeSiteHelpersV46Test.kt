package com.example.data.anime

import com.example.data.model.AnimeSiteDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AnimeSiteHelpersV46Test {

  @Test
  fun `decodeAnimeNinjaPoster routes anilist cover through Photon CDN i0`() {
    val input =
      "https://www.anime-ninja.com/media/p/aHR0cHM6Ly9zNC5hbmlsaXN0LmNvL2ZpbGUvYW5pbGlzdGNkbi9tZWRpYS9hbmltZS9jb3Zlci9sYXJnZS9ieDIxLUVMU1l4M3lNUGNLTS5qcGc.webp"
    val expected =
      "https://i0.wp.com/s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx21-ELSYx3yMPcKM.jpg?w=480&ssl=1"
    assertEquals(expected, AnimeSiteHelpers.decodeAnimeNinjaPoster(input))
  }

  @Test
  fun `posterFallbackChain returns 4 stages for Photon URL`() {
    val photon =
      "https://i0.wp.com/s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx21-ELSYx3yMPcKM.jpg?w=480&ssl=1"
    val chain = AnimeSiteHelpers.posterFallbackChain(photon)
    assertEquals(4, chain.size)
    assertEquals(photon, chain[0])
    assertTrue(chain[1].startsWith("https://i1.wp.com/s4.anilist.co/"))
    assertTrue(chain[2].startsWith("https://i2.wp.com/s4.anilist.co/"))
    assertEquals(
      "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx21-ELSYx3yMPcKM.jpg",
      chain[3],
    )
  }

  @Test
  fun `refererForPoster returns null for Photon CDN`() {
    val url =
      "https://i0.wp.com/s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx21-ELSYx3yMPcKM.jpg?w=480&ssl=1"
    assertNull(AnimeSiteHelpers.refererForPoster(url, "https://www.anime-ninja.com"))
    assertNull(
      AnimeSiteHelpers.refererForPoster(
        "https://i2.wp.com/vod.ninjaotaku.com/stream/abc/poster.jpg?w=360&ssl=1",
        "https://www.anime-ninja.com",
      )
    )
  }

  @Test
  fun `buildListUrl for animster movie uses anime-movie path`() {
    val site = AnimeSiteDto(
      siteKey = "animster",
      name = "انیمستر",
      baseUrl = "https://animster.com",
    )
    assertEquals(
      "https://animster.com/archive/type/anime-movie",
      AnimeSiteHelpers.buildListUrl(site, page = 1, genreKey = "movie"),
    )
    assertEquals(
      "https://animster.com/archive/type/anime-movie?page=2",
      AnimeSiteHelpers.buildListUrl(site, page = 2, genreKey = "movie"),
    )
  }

  @Test
  fun `buildListUrl for animenub defaults to category series and supports movie`() {
    val site = AnimeSiteDto(
      siteKey = "animenub",
      name = "انیمه ناب",
      baseUrl = "https://animenub.ir",
      listPath = "/",
    )
    assertEquals(
      "https://animenub.ir/category/series",
      AnimeSiteHelpers.buildListUrl(site, page = 1, genreKey = "all"),
    )
    assertEquals(
      "https://animenub.ir/category/series/page/2/",
      AnimeSiteHelpers.buildListUrl(site, page = 2, genreKey = "all"),
    )
    assertEquals(
      "https://animenub.ir/category/movie",
      AnimeSiteHelpers.buildListUrl(site, page = 1, genreKey = "movie"),
    )
  }
}
