package com.example.data.media

import android.content.Context
import com.example.data.model.MediaThumbResponseDto
import com.example.data.remote.ApiResult
import com.example.data.repository.CardinalRepository
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Ultra-lightweight (~350-800 byte) micro-thumbnail fetcher for legacy media messages
 * that lack an inline `media.thumb`. Throttled to 3 concurrent requests, deduplicated
 * per message ID in-session, and cached on disk under `cacheDir/micro_thumbs`.
 * Never requests the full `media.url`.
 */
object RemoteMicroThumbFetcher {
  private val semaphore = Semaphore(permits = 3)
  private val attemptedIds = ConcurrentHashMap<Long, Boolean>()
  private val uploadedIds = ConcurrentHashMap<Long, Boolean>()
  private val localExtractAttemptedPaths = ConcurrentHashMap<String, Boolean>()

  private fun cacheFile(context: Context, msgId: Long): File {
    val dir = File(context.cacheDir, "micro_thumbs").apply { if (!exists()) mkdirs() }
    return File(dir, "$msgId.txt")
  }

  /** Marks this msgId as having attempted a write-once upload; returns true if first attempt in session. */
  fun markUploadAttempted(msgId: Long): Boolean {
    if (msgId <= 0L) return false
    return uploadedIds.putIfAbsent(msgId, true) == null
  }

  /** Ensures broken/unsupported local files are not repeatedly decoded on every scroll-back. */
  fun markLocalExtractAttempted(path: String): Boolean {
    if (path.isBlank()) return false
    if (localExtractAttemptedPaths.size > 1000) localExtractAttemptedPaths.clear()
    return localExtractAttemptedPaths.putIfAbsent(path, true) == null
  }

  fun saveLocalCache(
    context: Context,
    msgId: Long,
    thumb: String,
    width: Int?,
    height: Int?,
  ) {
    if (msgId <= 0L || !thumb.startsWith("data:image/", ignoreCase = true)) return
    runCatching {
      val w = width?.takeIf { it > 0 } ?: 0
      val h = height?.takeIf { it > 0 } ?: 0
      cacheFile(context, msgId).writeText("$w|$h|$thumb", Charsets.UTF_8)
    }
  }

  suspend fun fetchIfNeeded(
    context: Context,
    repo: CardinalRepository,
    msgId: Long,
    mediaUrl: String,
  ): MediaThumbResponseDto? =
    withContext(Dispatchers.IO) {
      if (msgId <= 0L || mediaUrl.isBlank()) return@withContext null

      // 1. Check disk cache first (zero network)
      val file = cacheFile(context, msgId)
      if (file.exists() && file.length() > 0L) {
        val cached = parseDiskEntry(msgId, runCatching { file.readText(Charsets.UTF_8) }.getOrNull())
        if (cached != null && !cached.thumb.isNullOrBlank()) {
          BlurredThumbBitmapCache.putRawThumb(mediaUrl, cached.thumb)
          MediaAspectRatioCache.putDimensions(mediaUrl, cached.width, cached.height)
          return@withContext cached
        }
      }

      // 2. Ensure at most one server request per msgId per session
      if (attemptedIds.putIfAbsent(msgId, true) != null) return@withContext null

      semaphore.withPermit {
        when (val res = repo.fetchMediaMicroThumb(msgId)) {
          is ApiResult.Success -> {
            val dto = res.data
            val validThumb = dto.thumb?.takeIf { it.startsWith("data:image/", ignoreCase = true) }
            if (validThumb != null) {
              BlurredThumbBitmapCache.putRawThumb(mediaUrl, validThumb)
              MediaAspectRatioCache.putDimensions(mediaUrl, dto.width, dto.height)
              runCatching {
                val w = dto.width ?: 0
                val h = dto.height ?: 0
                file.writeText("$w|$h|$validThumb", Charsets.UTF_8)
              }
              dto.copy(msgId = msgId, thumb = validThumb)
            } else {
              null
            }
          }
          is ApiResult.Error -> null
        }
      }
    }

  private fun parseDiskEntry(msgId: Long, raw: String?): MediaThumbResponseDto? {
    if (raw.isNullOrBlank()) return null
    return if (raw.startsWith("data:image/", ignoreCase = true)) {
      MediaThumbResponseDto(msgId = msgId, thumb = raw.trim())
    } else {
      val firstSep = raw.indexOf('|')
      val secondSep = if (firstSep >= 0) raw.indexOf('|', firstSep + 1) else -1
      if (firstSep < 0 || secondSep < 0) return null
      val w = raw.substring(0, firstSep).toIntOrNull()?.takeIf { it > 0 }
      val h = raw.substring(firstSep + 1, secondSep).toIntOrNull()?.takeIf { it > 0 }
      val thumb = raw.substring(secondSep + 1).trim()
      if (!thumb.startsWith("data:image/", ignoreCase = true)) return null
      MediaThumbResponseDto(msgId = msgId, thumb = thumb, width = w, height = h)
    }
  }
}
