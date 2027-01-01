package com.example.data.media

import android.content.Context
import androidx.compose.runtime.Immutable
import com.example.data.model.SaveGifRequest
import com.example.data.model.SavedGifDto
import com.example.data.remote.ApiResult
import com.example.data.repository.CardinalRepository
import com.example.util.Formatters
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Protocol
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
  val thumb: String? = null,
  val width: Int? = null,
  val height: Int? = null,
)

class CardinalGifRepository(context: Context) {
  private val storageFile = File(context.applicationContext.filesDir, "saved_gifs_v2.json")
  private val lock = Any()
  private val diskWriteLock = Any()
  private val syncMutex = Mutex()
  private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private var diskHydrated = false
  private val pendingSaves = ConcurrentHashMap<String, GifItem>()
  private val pendingDeletes: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

  private val _savedGifsFlow = MutableStateFlow<List<GifItem>>(emptyList())
  val savedGifsFlow: StateFlow<List<GifItem>> = _savedGifsFlow.asStateFlow()

  private val _isSyncingFlow = MutableStateFlow(false)
  val isSyncingFlow: StateFlow<Boolean> = _isSyncingFlow.asStateFlow()

  init {
    repoScope.launch {
      synchronized(lock) {
        ensureDiskHydratedLocked()
      }
    }
  }

  private fun normalizeGifUrl(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return ""
    return (Formatters.resolveMediaUrl(trimmed) ?: trimmed).trim()
  }

  private fun ensureDiskHydratedLocked() {
    if (diskHydrated) return
    diskHydrated = true
    val loaded = readSavedFromDisk()
    if (loaded.isEmpty()) return
    val current = _savedGifsFlow.value
    if (current.isEmpty()) {
      _savedGifsFlow.value = loaded.filterNot { it.url in pendingDeletes }
    } else {
      val seen = HashSet<String>(current.size + loaded.size)
      val merged = ArrayList<GifItem>(current.size + loaded.size)
      for (item in current) {
        if (item.url !in pendingDeletes && seen.add(item.url)) merged.add(item)
      }
      for (item in loaded) {
        if (item.url !in pendingDeletes && seen.add(item.url)) merged.add(item)
      }
      _savedGifsFlow.value = merged.take(MAX_SAVED_GIFS)
    }
  }

  fun isGifSaved(url: String): Boolean {
    val cleanUrl = normalizeGifUrl(url)
    if (cleanUrl.isBlank()) return false
    return _savedGifsFlow.value.any { it.url == cleanUrl }
  }

  private fun scheduleWriteSavedToDisk(items: List<GifItem>) {
    repoScope.launch {
      synchronized(diskWriteLock) {
        writeSavedToDisk(items)
      }
    }
  }

  fun saveGifLocal(item: GifItem): GifItem? {
    val cleanUrl = normalizeGifUrl(item.url)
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
    val snapshotToPersist: List<GifItem>
    val merged: GifItem
    synchronized(lock) {
      ensureDiskHydratedLocked()
      pendingDeletes.remove(cleanUrl)
      val currentList = _savedGifsFlow.value
      val existing = currentList.firstOrNull { it.url == cleanUrl }
      merged =
        normalized.copy(
          id = if (normalized.id == 0L && existing != null && existing.id > 0L) existing.id else normalized.id,
          thumb = normalized.thumb?.takeIf { it.isNotBlank() } ?: existing?.thumb?.takeIf { it.isNotBlank() },
          width = normalized.width?.takeIf { it > 0 } ?: existing?.width?.takeIf { it > 0 },
          height = normalized.height?.takeIf { it > 0 } ?: existing?.height?.takeIf { it > 0 },
        )
      val updated =
        (listOf(merged) + currentList.filterNot { it.url == cleanUrl })
          .take(MAX_SAVED_GIFS)
      _savedGifsFlow.value = updated
      snapshotToPersist = updated
    }
    scheduleWriteSavedToDisk(snapshotToPersist)
    return merged
  }

  fun removeSavedGifLocal(url: String): Long? {
    val cleanUrl = normalizeGifUrl(url)
    if (cleanUrl.isBlank()) return null
    val snapshotToPersist: List<GifItem>
    val removedId: Long?
    synchronized(lock) {
      ensureDiskHydratedLocked()
      pendingSaves.remove(cleanUrl)
      val currentList = _savedGifsFlow.value
      removedId = currentList.firstOrNull { it.url == cleanUrl }?.id?.takeIf { it > 0L }
      val updated = currentList.filterNot { it.url == cleanUrl }
      _savedGifsFlow.value = updated
      snapshotToPersist = updated
    }
    scheduleWriteSavedToDisk(snapshotToPersist)
    return removedId
  }

  private fun buildSaveRequest(item: GifItem): SaveGifRequest {
    val typeStr = if (item.isVideo) "video" else "image"
    val fmt = item.format.ifBlank { inferExtension(item.url, "", item.isVideo) }.lowercase(Locale.ROOT)
    val mimeStr =
      item.mime.ifBlank {
        if (item.isVideo) "video/${if (fmt == "mov") "quicktime" else fmt}" else "image/gif"
      }
    val fname = item.filename.ifBlank { null }
    val sizeVal = item.sizeBytes.takeIf { it > 0L }
    val durVal = item.durationSec.takeIf { it > 0 }?.toDouble()
    return SaveGifRequest(
      url = item.url,
      mediaUrl = item.url,
      type = typeStr,
      mediaType = typeStr,
      filename = fname,
      mediaFilename = fname,
      format = fmt,
      mediaFormat = fmt,
      mime = mimeStr,
      mediaMime = mimeStr,
      sizeBytes = sizeVal,
      mediaSizeBytes = sizeVal,
      durationSec = durVal,
      isVideo = item.isVideo,
      thumb = item.thumb?.takeIf { it.startsWith("data:image/", ignoreCase = true) },
      width = item.width?.takeIf { it > 0 },
      height = item.height?.takeIf { it > 0 },
    )
  }

  private suspend fun pushGifToServerInternal(repo: CardinalRepository, saved: GifItem) {
    val req = buildSaveRequest(saved)
    when (val res = repo.saveGifToServer(req)) {
      is ApiResult.Success -> {
        val serverDto = res.data.gif
        val mapped = serverDto?.toGifItem()
        var snapshotToPersist: List<GifItem>? = null
        synchronized(lock) {
          ensureDiskHydratedLocked()
          pendingSaves.remove(saved.url)
          if (saved.url in pendingDeletes) return@synchronized
          val resolvedItem =
            if (mapped != null) {
              mapped.copy(
                thumb = mapped.thumb?.takeIf { it.isNotBlank() } ?: saved.thumb?.takeIf { it.isNotBlank() },
                width = mapped.width?.takeIf { it > 0 } ?: saved.width?.takeIf { it > 0 },
                height = mapped.height?.takeIf { it > 0 } ?: saved.height?.takeIf { it > 0 },
              )
            } else {
              saved
            }
          val updated =
            (listOf(resolvedItem) +
                _savedGifsFlow.value.filterNot { it.url == resolvedItem.url })
              .take(MAX_SAVED_GIFS)
          _savedGifsFlow.value = updated
          snapshotToPersist = updated
        }
        snapshotToPersist?.let { items ->
          synchronized(diskWriteLock) { writeSavedToDisk(items) }
        }
      }
      else -> Unit
    }
  }

  suspend fun syncFromServer(repo: CardinalRepository) {
    if (!syncMutex.tryLock()) return
    _isSyncingFlow.value = true
    try {
      withContext(Dispatchers.IO) {
        synchronized(lock) { ensureDiskHydratedLocked() }
        when (val res = repo.listSavedGifs()) {
          is ApiResult.Success -> {
            val rawDtos = res.data.gifs
            val serverItems =
              rawDtos
                .mapNotNull { it.toGifItem() }
                .distinctBy { it.url }
                .take(MAX_SAVED_GIFS)

            // Defensive guard: never wipe local GIFs if backend returned rows that failed field mapping
            if (rawDtos.isNotEmpty() && serverItems.isEmpty()) {
              return@withContext
            }

            val unsyncedToPush = ArrayList<GifItem>()
            val finalSnapshot: List<GifItem>
            synchronized(lock) {
              ensureDiskHydratedLocked()
              val serverUrls = serverItems.mapTo(HashSet(serverItems.size)) { it.url }
              val localPending = ArrayList<GifItem>()
              val seen = HashSet<String>()

              // Keep in-flight/failed pending saves at the top and retry if missing on server
              for (pending in pendingSaves.values) {
                val url = normalizeGifUrl(pending.url)
                if (url.isNotBlank() && url !in pendingDeletes && seen.add(url)) {
                  val normalizedPending = pending.copy(url = url)
                  localPending.add(normalizedPending)
                  if (url !in serverUrls) {
                    unsyncedToPush.add(normalizedPending)
                  }
                }
              }

              // Keep recently saved local items (id == 0L) that haven't appeared on server yet
              for (local in _savedGifsFlow.value) {
                val url = local.url
                if (url.isBlank() || url in pendingDeletes) continue
                if (local.id == 0L && url !in serverUrls && seen.add(url)) {
                  localPending.add(local)
                  unsyncedToPush.add(local)
                }
              }

              val merged = ArrayList<GifItem>(localPending.size + serverItems.size)
              merged.addAll(localPending)
              for (srv in serverItems) {
                if (srv.url !in pendingDeletes && seen.add(srv.url)) {
                  merged.add(srv)
                }
              }

              finalSnapshot = merged.take(MAX_SAVED_GIFS)
              _savedGifsFlow.value = finalSnapshot
            }
            synchronized(diskWriteLock) { writeSavedToDisk(finalSnapshot) }

            // Opportunistically re-push local unsynced items in the background
            for (item in unsyncedToPush.take(6)) {
              repoScope.launch {
                runCatching { pushGifToServerInternal(repo, item) }
              }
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
    @Suppress("UNUSED_PARAMETER") scope: CoroutineScope? = null,
  ) {
    val saved = saveGifLocal(item) ?: return
    pendingSaves[saved.url] = saved
    // Always launch on application-lifetime repoScope so dismissing menus/lightboxes never cancels POST /gifs
    repoScope.launch {
      pushGifToServerInternal(repo, saved)
    }
  }

  fun removeGifAndSync(
    repo: CardinalRepository,
    url: String,
    @Suppress("UNUSED_PARAMETER") scope: CoroutineScope? = null,
  ) {
    val cleanUrl = normalizeGifUrl(url)
    if (cleanUrl.isBlank()) return
    pendingDeletes.add(cleanUrl)
    val removedId = removeSavedGifLocal(cleanUrl)
    repoScope.launch {
      when (repo.deleteSavedGifFromServer(id = removedId, mediaUrl = cleanUrl)) {
        is ApiResult.Success -> pendingDeletes.remove(cleanUrl)
        else -> Unit
      }
    }
  }

  private fun SavedGifDto.toGifItem(): GifItem? {
    val cleanUrl = normalizeGifUrl(effectiveUrl)
    if (cleanUrl.isBlank()) return null
    val rawFmt = effectiveFormat.orEmpty()
    val rawMime = effectiveMime.orEmpty()
    val ext = inferExtension(cleanUrl, rawFmt, effectiveIsVideo)
    val videoFlag =
      effectiveIsVideo || ext in VIDEO_EXTENSIONS || rawMime.startsWith("video/", ignoreCase = true)
    return GifItem(
      id = id,
      url = cleanUrl,
      filename = effectiveFilename.orEmpty().ifBlank { cleanUrl.substringAfterLast('/').substringBefore('?').ifBlank { "gif.$ext" } },
      format = rawFmt.ifBlank { ext }.lowercase(Locale.ROOT),
      mime = rawMime.ifBlank { if (videoFlag) "video/${if (ext == "mov") "quicktime" else ext}" else "image/gif" },
      sizeBytes = effectiveSizeBytes ?: 0L,
      durationSec = effectiveDurationSec,
      isVideo = videoFlag,
      savedAt = System.currentTimeMillis(),
      thumb = thumb?.takeIf { it.startsWith("data:image/", ignoreCase = true) },
      width = width?.takeIf { it > 0 },
      height = height?.takeIf { it > 0 },
    )
  }

  private fun readSavedFromDisk(): List<GifItem> =
    runCatching {
      if (!storageFile.exists()) return emptyList()
      val arr = JSONArray(storageFile.readText(Charsets.UTF_8))
      val result = ArrayList<GifItem>(arr.length())
      for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        val url = normalizeGifUrl(obj.optString("url"))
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
            thumb = obj.optString("thumb", "").takeIf { it.startsWith("data:image/", ignoreCase = true) },
            width = obj.optInt("width", 0).takeIf { it > 0 },
            height = obj.optInt("height", 0).takeIf { it > 0 },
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
        item.thumb?.takeIf { it.startsWith("data:image/", ignoreCase = true) }?.let { obj.put("thumb", it) }
        item.width?.takeIf { it > 0 }?.let { obj.put("width", it) }
        item.height?.takeIf { it > 0 }?.let { obj.put("height", it) }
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
  private val prefetchSemaphore = Semaphore(permits = 2)
  @Volatile private var cachedDir: File? = null
  private val memoryCache = ConcurrentHashMap<String, File>()
  private val httpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .dns(Ipv4FirstDns)
      .protocols(listOf(Protocol.HTTP_1_1))
      .connectTimeout(45L, TimeUnit.SECONDS)
      .readTimeout(60L, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .retryOnConnectionFailure(true)
      .build()
  }

  private fun cacheDir(context: Context): File {
    val existing = cachedDir
    if (existing != null && existing.exists()) return existing
    return File(context.applicationContext.cacheDir, CACHE_DIR_NAME).apply {
      if (!exists()) mkdirs()
      cachedDir = this
    }
  }

  private fun targetFile(context: Context, url: String): File {
    val ext = CardinalGifRepository.inferExtension(url, isVideoHint = true)
    val digest = MessageDigest.getInstance("SHA-256").digest(url.trim().toByteArray(Charsets.UTF_8))
    val hex = digest.joinToString("") { "%02x".format(it) }
    return File(cacheDir(context), "$hex.$ext")
  }

  /** Fast memory-only lookup safe to call from Compose UI without disk I/O or hashing. */
  fun peekCachedGifFile(context: Context, url: String): File? {
    val cleanUrl = (Formatters.resolveMediaUrl(url) ?: url).trim()
    if (cleanUrl.isBlank()) return null
    return memoryCache[cleanUrl]
  }

  /** Disk-backed lookup executed on Dispatchers.IO that also warms the in-memory index. */
  suspend fun peekCachedGifFileAsync(context: Context, url: String): File? =
    withContext(Dispatchers.IO) {
      val cleanUrl = (Formatters.resolveMediaUrl(url) ?: url).trim()
      if (cleanUrl.isBlank()) return@withContext null
      peekCachedGifFileDisk(context, cleanUrl)
    }

  private fun peekCachedGifFileDisk(context: Context, cleanUrl: String): File? {
    val cached = memoryCache[cleanUrl]
    if (cached != null) {
      if (cached.exists() && cached.length() > 128L) return cached
      memoryCache.remove(cleanUrl, cached)
    }
    val f = targetFile(context, cleanUrl)
    return if (f.exists() && f.length() > 128L) {
      memoryCache[cleanUrl] = f
      f
    } else {
      null
    }
  }

  suspend fun prefetchCachedGifFile(context: Context, url: String): File? =
    prefetchSemaphore.withPermit {
      resolveCachedGifFile(context, url)
    }

  suspend fun resolveCachedGifFile(context: Context, url: String): File? =
    withContext(Dispatchers.IO) {
      val cleanUrl = (Formatters.resolveMediaUrl(url) ?: url).trim()
      if (cleanUrl.isBlank()) return@withContext null
      if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
        val local = File(cleanUrl)
        return@withContext if (local.exists() && local.length() > 0L) local else null
      }

      val existing = peekCachedGifFileDisk(context, cleanUrl)
      if (existing != null) {
        existing.setLastModified(System.currentTimeMillis())
        return@withContext existing
      }

      downloadMutex.withLock {
        val recheck = peekCachedGifFileDisk(context, cleanUrl)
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
          memoryCache[cleanUrl] = dest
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
        if (file.delete()) {
          total -= len
          val deletedPath = file.absolutePath
          memoryCache.entries.removeIf { it.value.absolutePath == deletedPath }
        }
      }
    }
  }
}
