package com.example.data.media

import android.content.Context
import androidx.compose.runtime.Immutable
import com.example.data.model.SaveGifRequest
import com.example.data.model.SavedGifDto
import com.example.data.remote.ApiResult
import com.example.data.repository.CardinalRepository
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

@Immutable
data class GifItem(
  val id: Long = 0L,
  val url: String,
  val filename: String = "",
  val format: String = "gif",
  val mime: String = "image/gif",
  val sizeBytes: Long = 0L,
  val durationSec: Int = 0,
  val isVideo: Boolean = false,
  val savedAt: Long = 0L,
)

class CardinalGifRepository(context: Context) {
  private val storageFile = File(context.applicationContext.filesDir, "saved_gifs_v2.json")
  private val lock = Any()
  private val syncMutex = Mutex()

  private val _savedGifsFlow = MutableStateFlow<List<GifItem>>(emptyList())
  val savedGifsFlow: StateFlow<List<GifItem>> = _savedGifsFlow.asStateFlow()

  private val _isSyncingFlow = MutableStateFlow(false)
  val isSyncingFlow: StateFlow<Boolean> = _isSyncingFlow.asStateFlow()

  init {
    CoroutineScope(Dispatchers.IO).launch {
      val loaded = readSavedFromDisk()
      synchronized(lock) {
        if (_savedGifsFlow.value.isEmpty() && loaded.isNotEmpty()) {
          _savedGifsFlow.value = loaded
        }
      }
    }
  }

  fun isGifSaved(url: String): Boolean {
    val cleanUrl = url.trim()
    if (cleanUrl.isBlank()) return false
    return _savedGifsFlow.value.any { it.url == cleanUrl }
  }

  fun saveGifLocal(item: GifItem): GifItem? {
    val cleanUrl = item.url.trim()
    if (cleanUrl.isBlank()) return null
    val inferredExt = inferExtension(cleanUrl, item.format, item.isVideo)
    val inferredVideo =
      item.isVideo || inferredExt in VIDEO_EXTENSIONS || item.mime.startsWith("video/", ignoreCase = true)
    val normalized =
      item.copy(
        url = cleanUrl,
        filename = item.filename.ifBlank { cleanUrl.substringAfterLast('/').substringBefore('?').ifBlank { "gif.$inferredExt" } },
        format = item.format.ifBlank { inferredExt }.lowercase(Locale.ROOT),
        mime =
          item.mime.ifBlank {
            if (inferredVideo) "video/${if (inferredExt == "mov") "quicktime" else inferredExt}"
            else "image/gif"
          },
        isVideo = inferredVideo,
        savedAt = if (item.savedAt > 0L) item.savedAt else System.currentTimeMillis(),
      )
    synchronized(lock) {
      val existing = _savedGifsFlow.value.firstOrNull { it.url == cleanUrl }
      val merged =
        if (normalized.id == 0L && existing != null && existing.id > 0L) {
          normalized.copy(id = existing.id)
        } else {
          normalized
        }
      val updated =
        (listOf(merged) + _savedGifsFlow.value.filterNot { it.url == cleanUrl })
          .take(MAX_SAVED_GIFS)
      _savedGifsFlow.value = updated
      writeSavedToDisk(updated)
      return merged
    }
  }

  fun removeSavedGifLocal(url: String): Long? {
    val cleanUrl = url.trim()
    synchronized(lock) {
      val removedId = _savedGifsFlow.value.firstOrNull { it.url == cleanUrl }?.id?.takeIf { it > 0L }
      val updated = _savedGifsFlow.value.filterNot { it.url == cleanUrl }
      _savedGifsFlow.value = updated
      writeSavedToDisk(updated)
      return removedId
    }
  }

  suspend fun syncFromServer(repo: CardinalRepository) {
    if (!syncMutex.tryLock()) return
    _isSyncingFlow.value = true
    try {
      withContext(Dispatchers.IO) {
        when (val res = repo.listSavedGifs()) {
          is ApiResult.Success -> {
            val serverItems =
              res.data.gifs
                .mapNotNull { it.toGifItem() }
                .distinctBy { it.url }
                .take(MAX_SAVED_GIFS)
            synchronized(lock) {
              _savedGifsFlow.value = serverItems
              writeSavedToDisk(serverItems)
            }
          }
          else -> Unit
        }
      }
    } finally {
      _isSyncingFlow.value = false
      syncMutex.unlock()
    }
  }

  fun saveGifAndSync(
    repo: CardinalRepository,
    item: GifItem,
    scope: CoroutineScope,
  ) {
    val saved = saveGifLocal(item) ?: return
    scope.launch(Dispatchers.IO) {
      val req =
        SaveGifRequest(
          mediaUrl = saved.url,
          mediaFilename = saved.filename.ifBlank { null },
          mediaFormat = saved.format.ifBlank { null },
          mediaMime = saved.mime.ifBlank { null },
          mediaSizeBytes = saved.sizeBytes.takeIf { it > 0L },
          durationSec = saved.durationSec.takeIf { it > 0 },
          isVideo = saved.isVideo,
        )
      when (val res = repo.saveGifToServer(req)) {
        is ApiResult.Success -> {
          val serverDto = res.data.gif
          if (serverDto != null && serverDto.mediaUrl.isNotBlank()) {
            val mapped = serverDto.toGifItem()
            if (mapped != null) {
              synchronized(lock) {
                val updated =
                  (listOf(mapped) + _savedGifsFlow.value.filterNot { it.url == mapped.url })
                    .take(MAX_SAVED_GIFS)
                _savedGifsFlow.value = updated
                writeSavedToDisk(updated)
              }
            }
          }
        }
        else -> Unit
      }
    }
  }

  fun removeGifAndSync(
    repo: CardinalRepository,
    url: String,
    scope: CoroutineScope,
  ) {
    val cleanUrl = url.trim()
    if (cleanUrl.isBlank()) return
    val removedId = removeSavedGifLocal(cleanUrl)
    scope.launch(Dispatchers.IO) {
      runCatching {
        repo.deleteSavedGifFromServer(id = removedId, mediaUrl = cleanUrl)
      }
    }
  }

  private fun SavedGifDto.toGifItem(): GifItem? {
    val cleanUrl = mediaUrl.trim()
    if (cleanUrl.isBlank()) return null
    val ext = inferExtension(cleanUrl, mediaFormat.orEmpty(), isVideo)
    val videoFlag =
      isVideo || ext in VIDEO_EXTENSIONS || mediaMime.orEmpty().startsWith("video/", ignoreCase = true)
    return GifItem(
      id = id,
      url = cleanUrl,
      filename = mediaFilename.orEmpty().ifBlank { cleanUrl.substringAfterLast('/').substringBefore('?').ifBlank { "gif.$ext" } },
      format = mediaFormat.orEmpty().ifBlank { ext }.lowercase(Locale.ROOT),
      mime = mediaMime.orEmpty().ifBlank { if (videoFlag) "video/${if (ext == "mov") "quicktime" else ext}" else "image/gif" },
      sizeBytes = mediaSizeBytes ?: 0L,
      durationSec = durationSec ?: 0,
      isVideo = videoFlag,
      savedAt = System.currentTimeMillis(),
    )
  }

  private fun readSavedFromDisk(): List<GifItem> =
    runCatching {
      if (!storageFile.exists()) return emptyList()
      val arr = JSONArray(storageFile.readText(Charsets.UTF_8))
      val result = ArrayList<GifItem>(arr.length())
      for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        val url = obj.optString("url").trim()
        if (url.isBlank()) continue
        val isVid = obj.optBoolean("isVideo", false)
        val fmt = obj.optString("format", inferExtension(url, "", isVid)).ifBlank { "gif" }
        result.add(
          GifItem(
            id = obj.optLong("id", 0L),
            url = url,
            filename = obj.optString("filename", obj.optString("title", "")),
            format = fmt,
            mime = obj.optString("mime", if (isVid) "video/mp4" else "image/gif"),
            sizeBytes = obj.optLong("sizeBytes", 0L),
            durationSec = obj.optInt("durationSec", 0),
            isVideo = isVid || fmt.lowercase(Locale.ROOT) in VIDEO_EXTENSIONS,
            savedAt = obj.optLong("savedAt", 0L),
          )
        )
      }
      result.distinctBy { it.url }.take(MAX_SAVED_GIFS)
    }.getOrDefault(emptyList())

  private fun writeSavedToDisk(items: List<GifItem>) {
    runCatching {
      val arr = JSONArray()
      items.take(MAX_SAVED_GIFS).forEach { item ->
        val obj = JSONObject()
        obj.put("id", item.id)
        obj.put("url", item.url)
        obj.put("filename", item.filename)
        obj.put("format", item.format)
        obj.put("mime", item.mime)
        obj.put("sizeBytes", item.sizeBytes)
        obj.put("durationSec", item.durationSec)
        obj.put("isVideo", item.isVideo)
        obj.put("savedAt", item.savedAt)
        arr.put(obj)
      }
      val parent = storageFile.parentFile
      if (parent != null && !parent.exists()) parent.mkdirs()
      val tmpFile = File(storageFile.parentFile, "${storageFile.name}.tmp")
      tmpFile.writeText(arr.toString(), Charsets.UTF_8)
      if (!tmpFile.renameTo(storageFile)) {
        storageFile.writeText(arr.toString(), Charsets.UTF_8)
        tmpFile.delete()
      }
    }
  }

  companion object {
    private const val MAX_SAVED_GIFS = 120
    private val VIDEO_EXTENSIONS = setOf("mp4", "webm", "mov", "m4v", "mkv")

    fun inferExtension(url: String, formatHint: String = "", isVideoHint: Boolean = false): String {
      val cleanHint = formatHint.trim().trimStart('.').lowercase(Locale.ROOT)
      if (cleanHint.isNotBlank() && cleanHint.length <= 5) return cleanHint
      val pathExt = url.substringBefore('?').substringAfterLast('.', "").lowercase(Locale.ROOT)
      if (pathExt in setOf("mp4", "webm", "mov", "m4v", "mkv", "gif", "webp")) return pathExt
      return if (isVideoHint) "mp4" else "gif"
    }
  }
}

object GifStreamCache {
  private const val CACHE_DIR_NAME = "gif_stream_cache"
  private const val MAX_CACHE_BYTES = 60L * 1024L * 1024L
  private const val USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

  private val downloadMutex = Mutex()
  private val httpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(25L, TimeUnit.SECONDS)
      .readTimeout(25L, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .retryOnConnectionFailure(true)
      .build()
  }

  private fun cacheDir(context: Context): File =
    File(context.applicationContext.cacheDir, CACHE_DIR_NAME).apply {
      if (!exists()) mkdirs()
    }

  private fun targetFile(context: Context, url: String): File {
    val ext = CardinalGifRepository.inferExtension(url, isVideoHint = true)
    val digest = MessageDigest.getInstance("SHA-256").digest(url.trim().toByteArray(Charsets.UTF_8))
    val hex = digest.joinToString("") { "%02x".format(it) }
    return File(cacheDir(context), "$hex.$ext")
  }

  fun peekCachedGifFile(context: Context, url: String): File? {
    val cleanUrl = url.trim()
    if (cleanUrl.isBlank()) return null
    val f = targetFile(context, cleanUrl)
    return if (f.exists() && f.length() > 128L) f else null
  }

  suspend fun resolveCachedGifFile(context: Context, url: String): File? =
    withContext(Dispatchers.IO) {
      val cleanUrl = url.trim()
      if (cleanUrl.isBlank()) return@withContext null
      if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
        val local = File(cleanUrl)
        return@withContext if (local.exists() && local.length() > 0L) local else null
      }

      val existing = peekCachedGifFile(context, cleanUrl)
      if (existing != null) {
        existing.setLastModified(System.currentTimeMillis())
        return@withContext existing
      }

      downloadMutex.withLock {
        val recheck = peekCachedGifFile(context, cleanUrl)
        if (recheck != null) {
          recheck.setLastModified(System.currentTimeMillis())
          return@withContext recheck
        }

        val dest = targetFile(context, cleanUrl)
        val part = File(dest.parentFile, "${dest.name}.part")
        val ok =
          runCatching {
            val req =
              Request.Builder()
                .url(cleanUrl)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            httpClient.newCall(req).execute().use { res ->
              if (!res.isSuccessful) return@use false
              val body = res.body ?: return@use false
              FileOutputStream(part).use { out ->
                body.byteStream().copyTo(out)
                out.flush()
              }
              if (part.length() <= 128L) {
                part.delete()
                return@use false
              }
              if (dest.exists()) dest.delete()
              if (!part.renameTo(dest)) {
                part.copyTo(dest, overwrite = true)
                part.delete()
              }
              dest.setLastModified(System.currentTimeMillis())
              true
            }
          }.getOrElse {
            part.delete()
            false
          }

        if (ok) {
          evictIfNeeded(context)
          dest
        } else {
          null
        }
      }
    }

  private fun evictIfNeeded(context: Context) {
    runCatching {
      val dir = cacheDir(context)
      val files = dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".part") } ?: return
      var total = files.sumOf { it.length() }
      if (total <= MAX_CACHE_BYTES) return
      val sorted = files.sortedBy { it.lastModified() }
      for (file in sorted) {
        if (total <= (MAX_CACHE_BYTES * 0.8).toLong()) break
        val len = file.length()
        if (file.delete()) total -= len
      }
    }
  }
}
