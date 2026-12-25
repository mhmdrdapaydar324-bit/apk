package com.example.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

// ==================== Lightweight Server v3.11.0 DTOs (0% Server Scraping) ====================

@JsonClass(generateAdapter = true)
data class AnimeAccessDto(
  @Json(name = "has_access") val hasAccess: Boolean = false,
  @Json(name = "is_premium_red") val isPremiumRed: Boolean = false,
  @Json(name = "can_access_anime_home") val canAccessAnimeHome: Boolean = false,
  @Json(name = "red_badge_expires_at") val redBadgeExpiresAt: String? = null,
  @Json(name = "red_badge_remaining_seconds") val redBadgeRemainingSeconds: Long = 0L,
  @Json(name = "red_badge_remaining_days") val redBadgeRemainingDays: Int = 0,
  @Json(name = "enabled_sites_count") val enabledSitesCount: Int = 0,
  @Json(name = "support_username") val supportUsername: String = "support",
  @Json(name = "lock_message") val lockMessage: String? = null,
)

@JsonClass(generateAdapter = true)
data class AnimeSiteDto(
  @Json(name = "id") val id: Int = 0,
  @Json(name = "site_key") val siteKey: String = "",
  @Json(name = "name") val name: String = "",
  @Json(name = "domain") val domain: String = "",
  @Json(name = "base_url") val baseUrl: String = "",
  @Json(name = "list_path") val listPath: String = "/",
  @Json(name = "page_pattern") val pagePattern: String = "{list}page/{page}/",
  @Json(name = "search_pattern") val searchPattern: String = "{base}/?s={query}",
  @Json(name = "accent_color") val accentColor: String = "#ef4444",
  @Json(name = "icon_emoji") val iconEmoji: String = "🎬",
  @Json(name = "description") val description: String? = null,
  @Json(name = "sort_order") val sortOrder: Int = 0,
)

@JsonClass(generateAdapter = true)
data class AnimeSitesResponseDto(
  @Json(name = "sites") val sites: List<AnimeSiteDto> = emptyList(),
  @Json(name = "count") val count: Int = 0,
  @Json(name = "red_badge_expires_at") val redBadgeExpiresAt: String? = null,
  @Json(name = "red_badge_remaining_seconds") val redBadgeRemainingSeconds: Long = 0L,
  @Json(name = "red_badge_remaining_days") val redBadgeRemainingDays: Int = 0,
)

@JsonClass(generateAdapter = true)
data class AnimeBookmarkDto(
  @Json(name = "id") val id: Long = 0L,
  @Json(name = "site_key") val siteKey: String = "",
  @Json(name = "site_name") val siteName: String = "",
  @Json(name = "url") val url: String = "",
  @Json(name = "title") val title: String = "",
  @Json(name = "poster") val poster: String? = null,
  @Json(name = "meta_text") val metaText: String? = null,
  @Json(name = "is_bookmarked") val isBookmarked: Boolean = true,
  @Json(name = "created_at") val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class AnimeBookmarksResponseDto(
  @Json(name = "bookmarks") val bookmarks: List<AnimeBookmarkDto> = emptyList(),
  @Json(name = "count") val count: Int = 0,
)

@JsonClass(generateAdapter = true)
data class AnimeBookmarkToggleRequest(
  @Json(name = "site_key") val siteKey: String,
  @Json(name = "url") val url: String,
  @Json(name = "title") val title: String,
  @Json(name = "poster") val poster: String? = null,
  @Json(name = "meta_text") val metaText: String? = null,
)

@JsonClass(generateAdapter = true)
data class AnimeBookmarkToggleResponseDto(
  @Json(name = "bookmarked") val bookmarked: Boolean = false,
  @Json(name = "id") val id: Long? = null,
  @Json(name = "removed_id") val removedId: Long? = null,
)

// ==================== On-Device Parsed Models (100% Local Extraction) ====================

data class AnimeGenreOption(
  val key: String,
  val label: String,
  val emoji: String,
)

data class AnimeCardItem(
  val siteKey: String,
  val siteName: String,
  val title: String,
  val url: String,
  val poster: String,
  val year: String = "",
  val rating: String = "",
  val badge: String = "",
  val meta: String = "",
  val genres: List<String> = emptyList(),
  val isBookmarked: Boolean = false,
)

data class AnimeListResult(
  val items: List<AnimeCardItem>,
  val page: Int,
  val hasNext: Boolean,
  val error: String? = null,
)

data class AnimeDownloadLink(
  val label: String,
  val quality: String,
  val size: String = "",
  val subType: String = "",
  val season: Int = 1,
  val seasonLabel: String = "فصل ۱",
  val episode: Int = 0,
  val episodeLabel: String = "نسخه کامل",
  val url: String,
  val isDir: Boolean = false,
)

data class AnimeStreamLink(
  val label: String,
  val quality: String,
  val season: Int = 1,
  val seasonLabel: String = "فصل ۱",
  val episode: Int = 0,
  val episodeLabel: String = "نسخه کامل",
  val thumbnail: String = "",
  val url: String,
  val playerType: String = "web", // "video" (ExoPlayer/HLS/MP4/MKV) | "web" (WebView) | "anime_ninja_vod"
  val isVip: Boolean = false,
  val subtitleUrl: String = "",
)

data class AnimeEpisodeBucket(
  val episode: Int,
  val label: String,
  val thumbnail: String = "",
  val downloads: List<AnimeDownloadLink>,
  val streams: List<AnimeStreamLink>,
)

data class AnimeSeasonBucket(
  val season: Int,
  val label: String,
  val episodes: List<AnimeEpisodeBucket>,
)

data class AnimeDetailResult(
  val siteKey: String,
  val siteName: String,
  val url: String,
  val title: String,
  val poster: String,
  val description: String = "",
  val year: String = "",
  val rating: String = "",
  val genres: List<String> = emptyList(),
  val downloads: List<AnimeDownloadLink> = emptyList(),
  val streams: List<AnimeStreamLink> = emptyList(),
  val seasons: List<AnimeSeasonBucket> = emptyList(),
  val episodeGroups: List<Pair<String, String>> = emptyList(), // label -> url (for Anime-Ninja)
  val notice: String = "",
  val isBookmarked: Boolean = false,
)

fun AnimeStreamLink.isNativeVideo(): Boolean {
  if (playerType == "video") return true
  val lower = url.substringBefore('?').lowercase()
  return lower.endsWith(".mp4") ||
    lower.endsWith(".m3u8") ||
    lower.endsWith(".mkv") ||
    lower.endsWith(".webm") ||
    lower.endsWith(".mov")
}

fun AnimeStreamLink.isHls(): Boolean =
  url.lowercase().contains(".m3u8")

fun AnimeDownloadLink.isPlayableVideo(): Boolean {
  if (isDir) return false
  val lower = url.substringBefore('?').lowercase()
  return lower.endsWith(".mp4") ||
    lower.endsWith(".m3u8") ||
    lower.endsWith(".mkv") ||
    lower.endsWith(".webm") ||
    lower.endsWith(".mov")
}
