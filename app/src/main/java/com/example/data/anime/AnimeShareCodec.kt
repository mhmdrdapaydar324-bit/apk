package com.example.data.anime

import org.json.JSONArray
import org.json.JSONObject

data class SharedAnimeCard(
  val siteKey: String,
  val siteName: String = "",
  val url: String,
  val title: String,
  val poster: String = "",
  val year: String = "",
  val rating: String = "",
  val genres: List<String> = emptyList(),
  val description: String = "",
)

/**
 * Shared web/Android protocol (v3.15.0 / v4.7.0) for embedding rich Anime cards
 * inside normal text chat messages without showing raw JSON in previews.
 */
object AnimeShareCodec {
  const val OPEN_TAG = "[[CARDINAL_ANIME_CARD_V1]]"
  const val CLOSE_TAG = "[[/CARDINAL_ANIME_CARD_V1]]"

  /** Holds a card clicked in ChatDetailScreen until AnimeHomeScreen consumes it. */
  @Volatile
  var pendingSharedAnimeToOpen: SharedAnimeCard? = null

  fun encode(card: SharedAnimeCard): String {
    val cleanRating = AnimeSiteHelpers.cleanValidRating(card.rating)
    val cleanYear = AnimeSiteHelpers.normalizePersianDigits(card.year).trim()
      .takeIf { it.isNotBlank() && !it.equals("null", true) && it != "[]" }
      .orEmpty()
    val genresArr = JSONArray()
    card.genres.map { it.trim() }.filter { it.isNotBlank() }.take(8).forEach { genresArr.put(it) }
    val safeTitle = card.title.trim().ifBlank {
      AnimeSiteHelpers.titleFromUrlSlug(card.url).ifBlank { card.siteName.trim().ifBlank { "انیمه" } }
    }
    val obj = JSONObject().apply {
      put("v", 1)
      put("site_key", card.siteKey.trim())
      put("site_name", card.siteName.trim())
      put("url", card.url.trim())
      put("title", safeTitle)
      put("poster", card.poster.trim())
      put("year", cleanYear)
      put("rating", cleanRating)
      put("genres", genresArr)
      put("description", card.description.trim().take(600))
    }
    return "$OPEN_TAG$obj$CLOSE_TAG"
  }

  fun decodeOrNull(body: String?): SharedAnimeCard? {
    if (body.isNullOrBlank()) return null
    val start = body.indexOf(OPEN_TAG)
    if (start < 0) return null
    val jsonStart = start + OPEN_TAG.length
    val end = body.indexOf(CLOSE_TAG, startIndex = jsonStart)
    if (end <= jsonStart) return null
    val rawJson = body.substring(jsonStart, end).trim()
    return runCatching {
      val obj = JSONObject(rawJson)
      val siteKey = optCleanString(obj, "site_key")
      val siteName = optCleanString(obj, "site_name")
      val url = optCleanString(obj, "url")
      if (url.isBlank()) return@runCatching null
      val rawTitle = optCleanString(obj, "title")
      val title = rawTitle.ifBlank {
        AnimeSiteHelpers.titleFromUrlSlug(url).ifBlank { siteName.ifBlank { "انیمه" } }
      }
      val genres = mutableListOf<String>()
      val gArr = obj.optJSONArray("genres")
      if (gArr != null) {
        for (i in 0 until gArr.length()) {
          val g = gArr.optString(i).trim()
          if (g.isNotBlank() && !g.equals("null", true)) genres.add(g)
        }
      }
      SharedAnimeCard(
        siteKey = siteKey,
        siteName = siteName,
        url = url,
        title = title,
        poster = optCleanString(obj, "poster"),
        year = optCleanString(obj, "year"),
        rating = AnimeSiteHelpers.cleanValidRating(optCleanString(obj, "rating")),
        genres = genres,
        description = optCleanString(obj, "description"),
      )
    }.getOrNull()
  }

  fun previewLabel(body: String?): String? {
    val card = decodeOrNull(body) ?: return null
    return "🎬 انیمه: ${card.title}"
  }

  private fun optCleanString(obj: JSONObject, key: String): String {
    if (!obj.has(key) || obj.isNull(key)) return ""
    val v = obj.opt(key) ?: return ""
    if (v is JSONArray || v is JSONObject) return ""
    val s = v.toString().trim()
    return if (s.equals("null", true) || s == "[]" || s == "{}") "" else s
  }
}
