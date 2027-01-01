package com.example.data.media

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import coil.Coil
import com.example.data.model.MediaDto
import com.example.data.remote.NetworkModule
import com.example.ui.components.clearDataUriBitmapCache
import com.example.util.Formatters
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Types
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.ConnectionPool
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request

enum class DownloadCategory(val folderName: String, val persianLabel: String) {
  IMAGE("images", "تصاویر"),
  GIF("gifs", "گیف‌ها"),
  VOICE("voices", "پیام‌های صوتی"),
  VIDEO("videos", "ویدیوها"),
  FILE("files", "سایر فایل‌ها"),
}

@JsonClass(generateAdapter = true)
data class DownloadedFileRecord(
  val id: String,
  val url: String,
  val localPath: String,
  val fileName: String,
  val mimeType: String,
  val category: DownloadCategory,
  val sizeBytes: Long,
  val downloadedAtMs: Long,
  val chatTitle: String? = null,
)

sealed interface DownloadState {
  data object Idle : DownloadState
  data class Downloading(val progress: Float, val bytesRead: Long, val totalBytes: Long) : DownloadState
  data class Completed(val record: DownloadedFileRecord) : DownloadState
  data class Failed(val message: String) : DownloadState
}

data class StorageSummary(
  val imageBytes: Long = 0L,
  val imageCount: Int = 0,
  val gifBytes: Long = 0L,
  val gifCount: Int = 0,
  val voiceBytes: Long = 0L,
  val voiceCount: Int = 0,
  val videoBytes: Long = 0L,
  val videoCount: Int = 0,
  val fileBytes: Long = 0L,
  val fileCount: Int = 0,
  val imageCacheBytes: Long = 0L,
  val videoStreamCacheBytes: Long = 0L,
) {
  val totalDownloadsBytes: Long get() = imageBytes + gifBytes + voiceBytes + videoBytes + fileBytes
  val totalDownloadsCount: Int get() = imageCount + gifCount + voiceCount + videoCount + fileCount
}

class CardinalDownloadManager(
  private val appContext: Context,
  sharedClient: OkHttpClient? = null,
) {
  private val rootDir: File = File(appContext.filesDir, "cardinal_downloads")
  private val indexFile: File = File(rootDir, "downloads_index.json")
  private val listType = Types.newParameterizedType(List::class.java, DownloadedFileRecord::class.java)
  private val indexAdapter = NetworkModule.moshi.adapter<List<DownloadedFileRecord>>(listType)

  private val client: OkHttpClient =
    (sharedClient?.newBuilder() ?: OkHttpClient.Builder())
      .followRedirects(true)
      .followSslRedirects(true)
      .retryOnConnectionFailure(true)
      .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
      .connectTimeout(25, TimeUnit.SECONDS)
      .readTimeout(120, TimeUnit.SECONDS)
      .build()

  private val downloadConnectionPool = ConnectionPool(4, 90, TimeUnit.SECONDS)
  private val downloadBaseClient: OkHttpClient by lazy {
    client
      .newBuilder()
      .dns(Ipv4FirstDns)
      .protocols(listOf(Protocol.HTTP_1_1))
      .connectionPool(downloadConnectionPool)
      .connectTimeout(90, TimeUnit.SECONDS)
      .readTimeout(180, TimeUnit.SECONDS)
      .writeTimeout(90, TimeUnit.SECONDS)
      .callTimeout(0, TimeUnit.SECONDS)
      .retryOnConnectionFailure(true)
      .followRedirects(true)
      .followSslRedirects(true)
      .build()
  }

  private val indexLock = Any()
  private val recordsByUrl = ConcurrentHashMap<String, DownloadedFileRecord>()
  private val recordsById = ConcurrentHashMap<String, DownloadedFileRecord>()
  private val fileExistsCache = ConcurrentHashMap<String, Boolean>()
  private val activeCalls = ConcurrentHashMap<String, Call>()

  private val _recordsFlow = MutableStateFlow<List<DownloadedFileRecord>>(emptyList())
  val recordsFlow: StateFlow<List<DownloadedFileRecord>> = _recordsFlow.asStateFlow()

  private val _activeTasksFlow = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
  val activeTasksFlow: StateFlow<Map<String, DownloadState>> = _activeTasksFlow.asStateFlow()

  @Volatile private var hydrated = false

  fun normalizeLookupKey(url: String): String {
    val trimmed = url.trim()
    return Formatters.resolveMediaUrl(trimmed) ?: trimmed
  }

  fun hydrateIfNeeded() {
    if (!hydrated) {
      hydrateIndexFromDisk()
    }
  }

  private fun ensureDirectories() {
    runCatching {
      rootDir.mkdirs()
      DownloadCategory.entries.forEach { File(rootDir, it.folderName).mkdirs() }
    }
  }

  private fun hydrateIndexFromDisk() {
    synchronized(indexLock) {
      if (hydrated) return
      hydrated = true
      ensureDirectories()
      val loaded =
        runCatching {
          if (!indexFile.exists()) return@runCatching emptyList<DownloadedFileRecord>()
          indexAdapter.fromJson(indexFile.readText(Charsets.UTF_8)).orEmpty()
        }.getOrDefault(emptyList())

      val valid = ArrayList<DownloadedFileRecord>(loaded.size)
      var dirty = false
      for (rec in loaded) {
        val f = File(rec.localPath)
        if (f.exists() && f.isFile && f.length() > 0L) {
          val migratedCategory =
            if (
              rec.category != DownloadCategory.GIF &&
                (rec.fileName.endsWith(".gif", ignoreCase = true) ||
                  rec.mimeType.equals("image/gif", ignoreCase = true) ||
                  rec.localPath.contains("/gifs/"))
            ) {
              DownloadCategory.GIF
            } else {
              rec.category
            }
          val normalized =
            if (rec.sizeBytes != f.length() || migratedCategory != rec.category) {
              rec.copy(sizeBytes = f.length(), category = migratedCategory)
            } else {
              rec
            }
          if (normalized !== rec) dirty = true
          valid.add(normalized)
          val rawKey = normalized.url.trim()
          val normKey = normalizeLookupKey(normalized.url)
          recordsByUrl[rawKey] = normalized
          recordsByUrl[normKey] = normalized
          recordsById[normalized.id] = normalized
          fileExistsCache[normalized.localPath] = true
        } else {
          fileExistsCache[rec.localPath] = false
          dirty = true
        }
      }
      valid.sortByDescending { it.downloadedAtMs }
      _recordsFlow.value = valid
      if (dirty) {
        persistIndexLocked(valid)
      }
    }
  }

  private fun persistIndexLocked(list: List<DownloadedFileRecord>) {
    runCatching {
      val json = indexAdapter.toJson(list)
      val tmp = File(rootDir, "downloads_index.json.tmp")
      tmp.writeText(json, Charsets.UTF_8)
      if (!tmp.renameTo(indexFile)) {
        indexFile.writeText(json, Charsets.UTF_8)
        tmp.delete()
      }
    }
  }

  private fun upsertRecord(record: DownloadedFileRecord) {
    synchronized(indexLock) {
      val rawKey = record.url.trim()
      val normKey = normalizeLookupKey(record.url)
      recordsByUrl[rawKey] = record
      recordsByUrl[normKey] = record
      recordsById[record.id] = record
      fileExistsCache[record.localPath] = true
      val updated = recordsById.values.sortedByDescending { it.downloadedAtMs }
      _recordsFlow.value = updated
      persistIndexLocked(updated)
    }
  }

  private fun removeRecordsInternal(idsToRemove: Set<String>) {
    if (idsToRemove.isEmpty()) return
    synchronized(indexLock) {
      for (id in idsToRemove) {
        val rec = recordsById.remove(id)
        if (rec != null) {
          recordsByUrl.remove(rec.url.trim())
          recordsByUrl.remove(normalizeLookupKey(rec.url))
          fileExistsCache.remove(rec.localPath)
          runCatching { File(rec.localPath).delete() }
        }
      }
      val updated = recordsById.values.sortedByDescending { it.downloadedAtMs }
      _recordsFlow.value = updated
      persistIndexLocked(updated)
    }
    _activeTasksFlow.update { current ->
      val mutable = current.toMutableMap()
      mutable.entries.removeAll { (_, state) ->
        state is DownloadState.Completed && state.record.id in idsToRemove
      }
      mutable
    }
  }

  /** Fast O(1) memory lookup safe to call during LazyColumn composition. */
  fun getDownloadedRecord(url: String?): DownloadedFileRecord? {
    if (url.isNullOrBlank()) return null
    hydrateIfNeeded()
    val trimmed = url.trim()
    val resolved = normalizeLookupKey(trimmed)
    return recordsByUrl[resolved] ?: recordsByUrl[trimmed]
  }

  /** Fast O(1) cached existence check avoiding repeated stat() syscalls on the UI thread during scroll. */
  fun isFilePresentFast(path: String?): Boolean {
    if (path.isNullOrBlank()) return false
    fileExistsCache[path]?.let { return it }
    if (fileExistsCache.size > 2000) fileExistsCache.clear()
    val exists = runCatching { File(path).exists() }.getOrDefault(false)
    fileExistsCache[path] = exists
    return exists
  }

  /** Observes only the downloaded record for a specific URL so unrelated media cards don't recompose. */
  fun observeRecord(url: String?): kotlinx.coroutines.flow.Flow<DownloadedFileRecord?> {
    if (url.isNullOrBlank()) return kotlinx.coroutines.flow.flowOf(null)
    hydrateIfNeeded()
    val trimmed = url.trim()
    val resolved = normalizeLookupKey(trimmed)
    return recordsFlow
      .map { recordsByUrl[resolved] ?: recordsByUrl[trimmed] }
      .distinctUntilChanged()
  }

  fun registerPreDownloadedFile(
    url: String,
    sourceFile: File,
    fileName: String,
    category: DownloadCategory,
    mimeType: String? = null,
    chatTitle: String? = null,
  ): DownloadedFileRecord? {
    if (!sourceFile.exists() || sourceFile.length() <= 0L) return null
    val resolvedUrl = Formatters.resolveMediaUrl(url) ?: url
    val id = computeShortId(resolvedUrl)
    val sanitizedName = sanitizeFileName(fileName, category, resolvedUrl)
    val catDir = File(rootDir, category.folderName).apply { mkdirs() }
    val dest = File(catDir, "${id}_$sanitizedName")
    val copied =
      runCatching {
        if (sourceFile.absolutePath != dest.absolutePath) {
          sourceFile.copyTo(dest, overwrite = true)
        }
        true
      }.getOrDefault(false)
    if (!copied || !dest.exists()) return null

    val ext = sanitizedName.substringAfterLast('.', "").lowercase(Locale.US)
    val resolvedMime = mimeType ?: PomfUploadService.guessMimeType(ext) ?: defaultMime(category)
    val rec =
      DownloadedFileRecord(
        id = id,
        url = resolvedUrl,
        localPath = dest.absolutePath,
        fileName = sanitizedName,
        mimeType = resolvedMime,
        category = category,
        sizeBytes = dest.length(),
        downloadedAtMs = System.currentTimeMillis(),
        chatTitle = chatTitle,
      )
    upsertRecord(rec)
    _activeTasksFlow.update { it + (resolvedUrl to DownloadState.Completed(rec)) }
    return rec
  }

  suspend fun download(
    url: String,
    suggestedFileName: String? = null,
    mimeType: String? = null,
    category: DownloadCategory = DownloadCategory.FILE,
    chatTitle: String? = null,
    referer: String? = null,
  ): DownloadState = withContext(Dispatchers.IO) {
    val resolvedUrl = Formatters.resolveMediaUrl(url) ?: url
    if (!resolvedUrl.startsWith("http://", true) && !resolvedUrl.startsWith("https://", true)) {
      val fail = DownloadState.Failed("آدرس فایل معتبر نیست.")
      _activeTasksFlow.update { it + (resolvedUrl to fail) }
      return@withContext fail
    }

    recordsByUrl[resolvedUrl]?.let { existing ->
      val existingFile = File(existing.localPath)
      val isBadHtmlVideo =
        category == DownloadCategory.VIDEO &&
          existingFile.exists() &&
          existingFile.length() in 1L..8191L &&
          runCatching {
            val head = ByteArray(minOf(512, existingFile.length().toInt()))
            val n = existingFile.inputStream().use { it.read(head) }
            HtmlVideoUrlResolver.looksLikeHtml(head, n)
          }.getOrDefault(false)
      if (!isBadHtmlVideo && existingFile.exists() && existingFile.length() > 0L) {
        val completed = DownloadState.Completed(existing)
        _activeTasksFlow.update { it + (resolvedUrl to completed) }
        return@withContext completed
      } else {
        removeRecordsInternal(setOf(existing.id))
      }
    }

    // Avoid duplicate parallel downloads for the same URL.
    if (activeCalls.containsKey(resolvedUrl)) {
      return@withContext _activeTasksFlow.value[resolvedUrl] ?: DownloadState.Downloading(0f, 0L, -1L)
    }

    val id = computeShortId(resolvedUrl)
    val catDir = File(rootDir, category.folderName).apply { mkdirs() }
    val cleanName = sanitizeFileName(suggestedFileName, category, resolvedUrl)
    val finalFile = File(catDir, "${id}_$cleanName")
    val partFile = File(catDir, "${id}_$cleanName.part")

    _activeTasksFlow.update { it + (resolvedUrl to DownloadState.Downloading(0f, 0L, -1L)) }

    val cookieStore = ConcurrentHashMap<String, List<Cookie>>()
    val memoryCookieJar = object : CookieJar {
      override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val existing = cookieStore[url.host].orEmpty().associateBy { it.name }.toMutableMap()
        cookies.forEach { existing[it.name] = it }
        cookieStore[url.host] = existing.values.toList()
      }

      override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        return cookieStore[url.host].orEmpty().filter { it.expiresAt >= now }
      }
    }

    val downloadClient =
      downloadBaseClient
        .newBuilder()
        .cookieJar(memoryCookieJar)
        .build()

    val maxAttempts = 6
    val retryDelaysMs = longArrayOf(1200L, 2500L, 4000L, 6000L, 8000L)
    var lastErrorMsg = "دانلود ناموفق بود؛ اتصال اینترنت را بررسی کنید."
    var lastHeaderMime: String? = null
    var userCanceled = false
    var currentUrl = resolvedUrl
    var currentReferer: String? = referer?.trim()?.takeIf { it.startsWith("http", true) }
    var triedSelfReferer = false
    var triedHtmlRefererToggle = false
    var disableRangeForThisDownload = false
    var htmlHops = 0
    var attempt = 0

    if (category == DownloadCategory.VIDEO && GapfilmMediaResolver.isGapfilmOrH3xRedirect(currentUrl)) {
      val gf = GapfilmMediaResolver.resolve(currentUrl)
      if (gf?.isVpnBlocked == true) {
        val fail = DownloadState.Failed(gf.errorMessage)
        _activeTasksFlow.update { it + (resolvedUrl to fail) }
        return@withContext fail
      }
      val direct = gf?.downloadUrl?.takeIf { it.startsWith("http", true) }
      if (!direct.isNullOrBlank()) {
        currentUrl = direct
        currentReferer = null // Direct GapFilm/CDN file links work cleanly without cross-site Referer
      }
    }

    try {
      while (attempt < maxAttempts) {
        attempt++
        if (!_activeTasksFlow.value.containsKey(resolvedUrl)) {
          userCanceled = true
          break
        }
        val existingLen =
          if (!disableRangeForThisDownload && partFile.exists()) partFile.length().coerceAtLeast(0L)
          else 0L
        val reqBuilder =
          Request.Builder()
            .url(currentUrl)
            .header(
              "User-Agent",
              "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
            )
            .header("Accept", "*/*")
            .header("Accept-Language", "fa-IR,fa;q=0.9,en-US;q=0.8,en;q=0.7")
            .header("Accept-Encoding", "identity")
        val refHeader = currentReferer
        if (!refHeader.isNullOrBlank()) {
          reqBuilder.header("Referer", refHeader)
          // NEVER attach Origin header on plain GET file downloads — CDNs like Boxra/hxdl.ir reject cross-origin GETs!
        }
        if (existingLen > 0L) {
          reqBuilder.header("Range", "bytes=$existingLen-")
        }

        val call = downloadClient.newCall(reqBuilder.build())
        activeCalls[resolvedUrl] = call

        val response =
          suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { runCatching { call.cancel() } }
            try {
              val res = call.execute()
              if (cont.isActive) {
                cont.resume(res)
              } else {
                runCatching { res.close() }
              }
            } catch (_: Throwable) {
              if (cont.isActive) cont.resume(null)
            }
          }

        if (call.isCanceled()) {
          userCanceled = true
          break
        }

        if (response == null) {
          lastErrorMsg = "سرور دیر پاسخ داد؛ اتصال اینترنت را بررسی کنید."
          if (attempt < maxAttempts) {
            delay(retryDelaysMs.getOrElse(attempt - 1) { 4000L })
            continue
          }
          break
        }

        var attemptSucceeded = false
        var shouldRetry = false
        var followedHtmlHop = false
        response.use { res ->
          val code = res.code
          if (!res.isSuccessful && code != 206) {
            if (code in setOf(408, 429, 500, 502, 503, 504) && attempt < maxAttempts) {
              lastErrorMsg = "خطای موقت سرور (${Formatters.formatInt(code)}) هنگام دانلود."
              shouldRetry = true
              return@use
            }
            if (code == 403) {
              val errSnippet = runCatching { res.peekBody(2048L).string() }.getOrDefault("")
              if (errSnippet.contains("VPN", ignoreCase = true) ||
                errSnippet.contains("فیلترشکن") ||
                errSnippet.contains("باکسرا")
              ) {
                lastErrorMsg = "سرور دانلود HexDL با فیلترشکن کار نمی‌کند؛ لطفاً VPN خود را خاموش کنید و دوباره تلاش کنید."
                return@use
              }
              if (attempt < maxAttempts) {
                if (!currentReferer.isNullOrBlank() && !triedHtmlRefererToggle) {
                  // Direct Iranian download servers (hxdl.ir / h3x.ir / CDN) often require no Referer
                  triedHtmlRefererToggle = true
                  currentReferer = null
                  disableRangeForThisDownload = true
                  runCatching { partFile.delete() }
                  shouldRetry = true
                  return@use
                }
                if (currentReferer.isNullOrBlank() && !triedSelfReferer) {
                  triedSelfReferer = true
                  currentReferer = HtmlVideoUrlResolver.originForUrl(res.request.url.toString())
                  disableRangeForThisDownload = true
                  shouldRetry = !currentReferer.isNullOrBlank()
                  if (shouldRetry) return@use
                }
              }
            }
            if (code in setOf(416, 400, 501) && existingLen > 0L && attempt < maxAttempts) {
              // Range rejected: clear partial file and retry cleanly from byte 0
              runCatching { partFile.delete() }
              disableRangeForThisDownload = true
              shouldRetry = true
              return@use
            }
            lastErrorMsg = "خطای سرور (${Formatters.formatInt(code)}) هنگام دانلود."
            return@use
          }

          val body = res.body
          if (body == null) {
            lastErrorMsg = "پاسخ سرور خالی بود."
            shouldRetry = attempt < maxAttempts
            return@use
          }

          val isPartial = code == 206 && existingLen > 0L
          val baseOffset = if (isPartial) existingLen else 0L
          val total =
            if (isPartial) {
              val rangeTotal =
                res.header("Content-Range")
                  ?.substringAfter('/', "")
                  ?.trim()
                  ?.toLongOrNull()
              rangeTotal ?: if (body.contentLength() > 0L) baseOffset + body.contentLength() else -1L
            } else {
              body.contentLength()
            }

          val rawContentType = res.header("Content-Type")
          lastHeaderMime = rawContentType?.substringBefore(';')?.trim()?.takeIf { it.isNotBlank() }

          suspend fun tryFollowHtmlWrapper(initialBytes: ByteArray, initialLen: Int, src: java.io.InputStream): Boolean {
            if (category != DownloadCategory.VIDEO || htmlHops >= 3) return false
            val maxHtmlBytes = 256 * 1024
            val baos = java.io.ByteArrayOutputStream(maxOf(initialLen, 4096))
            if (initialLen > 0) baos.write(initialBytes, 0, initialLen)
            val tmp = ByteArray(16 * 1024)
            while (baos.size() < maxHtmlBytes) {
              val n = src.read(tmp)
              if (n <= 0) break
              val remain = maxHtmlBytes - baos.size()
              baos.write(tmp, 0, minOf(n, remain))
            }
            val html = baos.toString(Charsets.UTF_8.name())
            val finalReqUrl = res.request.url.toString()
            if (html.contains("فیلترشکن") || html.contains("VPN خود را قطع کنید", ignoreCase = true) || html.contains("باکسرا")) {
              lastErrorMsg = "فیلترشکن شما روشن است؛ برای دانلود از HexDL لطفاً VPN را خاموش کنید."
              return false
            }
            if (GapfilmMediaResolver.isGapfilmOrH3xRedirect(finalReqUrl) ||
              (html.contains("گپ فیلم") && html.contains("__NEXT_DATA__"))
            ) {
              val gf = GapfilmMediaResolver.resolve(finalReqUrl, htmlHint = html)
              if (gf?.isVpnBlocked == true) {
                lastErrorMsg = gf.errorMessage
                return false
              }
              val directGf = gf?.downloadUrl?.takeIf { it.startsWith("http", true) }
              if (!directGf.isNullOrBlank()) {
                currentUrl = directGf
                currentReferer = null
                htmlHops++
                disableRangeForThisDownload = true
                runCatching { partFile.delete() }
                followedHtmlHop = true
                return true
              }
            }
            val extracted = HtmlVideoUrlResolver.extractDirectVideoUrl(html, finalReqUrl)
            if (extracted != null && extracted != finalReqUrl) {
              currentReferer = finalReqUrl
              currentUrl = extracted
              htmlHops++
              disableRangeForThisDownload = true
              runCatching { partFile.delete() }
              followedHtmlHop = true
              return true
            }
            if (!triedHtmlRefererToggle && attempt < maxAttempts) {
              triedHtmlRefererToggle = true
              currentReferer = if (currentReferer.isNullOrBlank()) {
                HtmlVideoUrlResolver.originForUrl(finalReqUrl)
              } else {
                null
              }
              disableRangeForThisDownload = true
              runCatching { partFile.delete() }
              shouldRetry = true
              return false
            }
            lastErrorMsg = "این لینک مستقیم نیست و صفحه سایت اجازه دانلود خودکار نداد؛ می‌توانید از منوی گزینه، لینک را در مرورگر باز کنید."
            return false
          }

          val buf = ByteArray(32 * 1024)
          var readTotal = baseOffset
          var lastEmitMs = 0L
          var lastPct = -1

          try {
            body.byteStream().use { src ->
              if (category == DownloadCategory.VIDEO && !isPartial && htmlHops < 3 && HtmlVideoUrlResolver.isHtmlContentType(rawContentType)) {
                tryFollowHtmlWrapper(ByteArray(0), 0, src)
                return@use
              }

              FileOutputStream(partFile, isPartial).use { dst ->
                while (true) {
                  if (call.isCanceled()) {
                    userCanceled = true
                    return@use
                  }
                  val read = src.read(buf)
                  if (read <= 0) break
                  if (
                    category == DownloadCategory.VIDEO &&
                      !isPartial &&
                      readTotal == 0L &&
                      htmlHops < 3 &&
                      HtmlVideoUrlResolver.looksLikeHtml(buf, read)
                  ) {
                    dst.close()
                    runCatching { partFile.delete() }
                    tryFollowHtmlWrapper(buf, read, src)
                    return@use
                  }
                  dst.write(buf, 0, read)
                  readTotal += read
                  val now = SystemClock.elapsedRealtime()
                  val frac = if (total > 0L) (readTotal.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                  val pct = (frac * 100f).toInt()
                  if (now - lastEmitMs >= 150L || (pct != lastPct && pct == 100)) {
                    lastEmitMs = now
                    lastPct = pct
                    _activeTasksFlow.update {
                      it + (resolvedUrl to DownloadState.Downloading(frac, readTotal, total))
                    }
                  }
                }
                dst.flush()
              }
            }
          } catch (ce: CancellationException) {
            throw ce
          } catch (ioErr: Throwable) {
            if (call.isCanceled()) {
              userCanceled = true
              return@use
            }
            lastErrorMsg = "ارتباط با سرور قطع شد؛ دوباره تلاش کنید."
            shouldRetry = attempt < maxAttempts
            return@use
          }

          if (userCanceled || followedHtmlHop) return@use
          if (category == DownloadCategory.VIDEO && HtmlVideoUrlResolver.isHtmlContentType(rawContentType)) {
            runCatching { partFile.delete() }
            return@use
          }

          if (partFile.length() <= 0L || (total > 0L && readTotal != total)) {
            if (partFile.length() <= 0L && readTotal <= 0L) {
              lastErrorMsg = "فایل دانلودشده خالی بود."
            } else {
              lastErrorMsg = "دانلود ناقص بود. لطفاً دوباره تلاش کنید."
            }
            shouldRetry = attempt < maxAttempts
            return@use
          }

          attemptSucceeded = true
        }

        if (userCanceled) break
        if (followedHtmlHop) {
          attempt = (attempt - 1).coerceAtLeast(0)
          continue
        }
        if (attemptSucceeded) {
          if (finalFile.exists()) finalFile.delete()
          if (!partFile.renameTo(finalFile)) {
            partFile.copyTo(finalFile, overwrite = true)
            partFile.delete()
          }

          val ext = cleanName.substringAfterLast('.', "").lowercase(Locale.US)
          val safeHeaderMime =
            lastHeaderMime?.takeIf {
              it != "application/octet-stream" && !HtmlVideoUrlResolver.isHtmlContentType(it)
            }
          val resolvedMime =
            mimeType?.takeIf { it.isNotBlank() }
              ?: safeHeaderMime
              ?: PomfUploadService.guessMimeType(ext)
              ?: defaultMime(category)

          val record =
            DownloadedFileRecord(
              id = id,
              url = resolvedUrl,
              localPath = finalFile.absolutePath,
              fileName = cleanName,
              mimeType = resolvedMime,
              category = category,
              sizeBytes = finalFile.length(),
              downloadedAtMs = System.currentTimeMillis(),
              chatTitle = chatTitle,
            )
          upsertRecord(record)
          val completed = DownloadState.Completed(record)
          _activeTasksFlow.update { it + (resolvedUrl to completed) }
          return@withContext completed
        }
        if (shouldRetry && attempt < maxAttempts) {
          delay(retryDelaysMs.getOrElse(attempt - 1) { 4000L })
          continue
        }
        break
      }

      runCatching { partFile.delete() }
      if (userCanceled) {
        _activeTasksFlow.update { it - resolvedUrl }
        return@withContext DownloadState.Idle
      }
      val fail = DownloadState.Failed(lastErrorMsg)
      _activeTasksFlow.update { it + (resolvedUrl to fail) }
      return@withContext fail
    } catch (ce: CancellationException) {
      // Preserve partFile on coroutine cancellation so scrolling past auto-download items can resume cleanly.
      _activeTasksFlow.update { current ->
        if (current[resolvedUrl] is DownloadState.Downloading) current - resolvedUrl else current
      }
      throw ce
    } catch (e: Throwable) {
      runCatching { partFile.delete() }
      val state =
        if (userCanceled) DownloadState.Idle
        else DownloadState.Failed("خطا در دانلود فایل: ${e.localizedMessage ?: "نامشخص"}")
      _activeTasksFlow.update {
        if (state is DownloadState.Idle) it - resolvedUrl else it + (resolvedUrl to state)
      }
      return@withContext state
    } finally {
      activeCalls.remove(resolvedUrl)
    }
  }

  fun cancelDownload(url: String) {
    val resolvedUrl = Formatters.resolveMediaUrl(url) ?: url
    _activeTasksFlow.update { it - resolvedUrl }
    activeCalls.remove(resolvedUrl)?.let { runCatching { it.cancel() } }
  }

  fun openDownloadedFile(context: Context, record: DownloadedFileRecord) {
    val file = File(record.localPath)
    if (!file.exists()) {
      Toast.makeText(context, "فایل روی حافظه یافت نشد.", Toast.LENGTH_SHORT).show()
      removeRecordsInternal(setOf(record.id))
      return
    }
    runCatching {
      val uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
      val resolvedMime =
        record.mimeType.takeIf { it.isNotBlank() }
          ?: MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(file.extension.lowercase(Locale.US))
          ?: "*/*"
      val intent =
        Intent(Intent.ACTION_VIEW).apply {
          setDataAndType(uri, resolvedMime)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      context.startActivity(intent)
    }.onFailure {
      Toast.makeText(
        context,
        "برنامه‌ای برای باز کردن این نوع فایل روی گوشی شما یافت نشد.",
        Toast.LENGTH_LONG,
      ).show()
    }
  }

  fun shareDownloadedFile(context: Context, record: DownloadedFileRecord) {
    val file = File(record.localPath)
    if (!file.exists()) {
      Toast.makeText(context, "فایل روی حافظه یافت نشد.", Toast.LENGTH_SHORT).show()
      removeRecordsInternal(setOf(record.id))
      return
    }
    runCatching {
      val uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
      val intent =
        Intent(Intent.ACTION_SEND).apply {
          type = record.mimeType.ifBlank { "*/*" }
          putExtra(Intent.EXTRA_STREAM, uri)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
      val chooser =
        Intent.createChooser(intent, "اشتراک‌گذاری ${record.fileName}").apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      context.startActivity(chooser)
    }.onFailure {
      Toast.makeText(context, "امکان اشتراک‌گذاری این فایل وجود نداشت.", Toast.LENGTH_SHORT).show()
    }
  }

  suspend fun exportToPublicDeviceStorage(
    context: Context,
    record: DownloadedFileRecord,
  ): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      val src = File(record.localPath)
      if (!src.exists()) throw IllegalStateException("فایل روی حافظه برنامه یافت نشد.")

      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val resolver = context.contentResolver
        val (collection, relativePath, label) =
          when (record.category) {
            DownloadCategory.IMAGE ->
              Triple(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                Environment.DIRECTORY_PICTURES + "/Cardinal",
                "گالری (Pictures/Cardinal)",
              )
            DownloadCategory.VIDEO ->
              Triple(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                Environment.DIRECTORY_MOVIES + "/Cardinal",
                "گالری (Movies/Cardinal)",
              )
            else ->
              Triple(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                Environment.DIRECTORY_DOWNLOADS + "/Cardinal",
                "پوشه Downloads/Cardinal",
              )
          }

        val values =
          ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, record.fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, record.mimeType.ifBlank { "application/octet-stream" })
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
          }
        val uri: Uri =
          resolver.insert(collection, values)
            ?: throw IllegalStateException("ثبت فایل در حافظه گوشی انجام نشد.")
        try {
          resolver.openOutputStream(uri)?.use { out ->
            src.inputStream().use { input -> input.copyTo(out, 32 * 1024) }
          } ?: throw IllegalStateException("امکان نوشتن در حافظه گوشی نبود.")
          values.clear()
          values.put(MediaStore.MediaColumns.IS_PENDING, 0)
          resolver.update(uri, values, null, null)
          "فایل در $label ذخیره شد."
        } catch (e: Throwable) {
          runCatching { resolver.delete(uri, null, null) }
          throw e
        }
      } else {
        val dir =
          context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.apply { mkdirs() }
            ?: throw IllegalStateException("فضای ذخیره‌سازی خارجی در دسترس نیست.")
        val dest = File(dir, record.fileName)
        src.copyTo(dest, overwrite = true)
        "فایل در ${dest.absolutePath} ذخیره شد."
      }
    }
  }

  suspend fun deleteRecord(id: String) = withContext(Dispatchers.IO) {
    removeRecordsInternal(setOf(id))
  }

  suspend fun deleteByCategory(category: DownloadCategory) = withContext(Dispatchers.IO) {
    val ids = recordsById.values.filter { it.category == category }.map { it.id }.toSet()
    removeRecordsInternal(ids)
    runCatching {
      File(rootDir, category.folderName).listFiles()?.forEach { f ->
        if (f.isFile) {
          fileExistsCache.remove(f.absolutePath)
          f.delete()
        }
      }
    }
  }

  suspend fun clearAllDownloads() = withContext(Dispatchers.IO) {
    val ids = recordsById.keys.toSet()
    removeRecordsInternal(ids)
    fileExistsCache.clear()
    DownloadCategory.entries.forEach { cat ->
      runCatching {
        File(rootDir, cat.folderName).listFiles()?.forEach { f ->
          if (f.isFile) f.delete()
        }
      }
    }
  }

  suspend fun clearImageCache(context: Context) = withContext(Dispatchers.IO) {
    clearDataUriBitmapCache()
    runCatching {
      val loader = Coil.imageLoader(context)
      loader.memoryCache?.clear()
      loader.diskCache?.clear()
    }
  }

  suspend fun clearVideoStreamCache(context: Context) = withContext(Dispatchers.IO) {
    CardinalVideoCache.clearStreamCache(context)
  }

  suspend fun computeStorageSummary(context: Context): StorageSummary = withContext(Dispatchers.IO) {
    hydrateIfNeeded()
    var imgBytes = 0L
    var imgCount = 0
    var gifBytes = 0L
    var gifCount = 0
    var voiceBytes = 0L
    var voiceCount = 0
    var videoBytes = 0L
    var videoCount = 0
    var fileBytes = 0L
    var fileCount = 0

    for (rec in recordsById.values) {
      when (rec.category) {
        DownloadCategory.IMAGE -> {
          imgBytes += rec.sizeBytes
          imgCount++
        }
        DownloadCategory.GIF -> {
          gifBytes += rec.sizeBytes
          gifCount++
        }
        DownloadCategory.VOICE -> {
          voiceBytes += rec.sizeBytes
          voiceCount++
        }
        DownloadCategory.VIDEO -> {
          videoBytes += rec.sizeBytes
          videoCount++
        }
        DownloadCategory.FILE -> {
          fileBytes += rec.sizeBytes
          fileCount++
        }
      }
    }

    val cacheDir = File(context.cacheDir, "cardinal_image_cache_v3")
    val cacheBytes = dirSizeBytes(cacheDir)
    val streamBytes = CardinalVideoCache.streamCacheSizeBytes(context)

    StorageSummary(
      imageBytes = imgBytes,
      imageCount = imgCount,
      gifBytes = gifBytes,
      gifCount = gifCount,
      voiceBytes = voiceBytes,
      voiceCount = voiceCount,
      videoBytes = videoBytes,
      videoCount = videoCount,
      fileBytes = fileBytes,
      fileCount = fileCount,
      imageCacheBytes = cacheBytes,
      videoStreamCacheBytes = streamBytes,
    )
  }

  suspend fun applyRetentionPolicyIfNeeded(policyDays: Int) = withContext(Dispatchers.IO) {
    hydrateIfNeeded()
    if (policyDays <= 0) return@withContext
    val cutoffMs = System.currentTimeMillis() - (policyDays.toLong() * 86_400_000L)
    val expiredIds =
      recordsById.values
        .filter { it.downloadedAtMs < cutoffMs }
        .map { it.id }
        .toSet()
    if (expiredIds.isNotEmpty()) {
      removeRecordsInternal(expiredIds)
    }
  }

  private fun dirSizeBytes(dir: File): Long {
    if (!dir.exists()) return 0L
    var sum = 0L
    runCatching {
      dir.walkTopDown().forEach { f ->
        if (f.isFile) sum += f.length()
      }
    }
    return sum
  }

  companion object {
    fun computeShortId(url: String): String {
      val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8))
      val sb = StringBuilder(16)
      for (i in 0 until 8) {
        sb.append(String.format(Locale.US, "%02x", digest[i]))
      }
      return sb.toString()
    }

    fun resolveCategory(media: MediaDto): DownloadCategory {
      val isFileMode = media.type.equals("file", ignoreCase = true) && !media.isVoice
      return when {
        !isFileMode && media.isGifMedia -> DownloadCategory.GIF
        media.isAudioOrVoice -> DownloadCategory.VOICE
        media.type.equals("image", ignoreCase = true) -> DownloadCategory.IMAGE
        media.type.equals("video", ignoreCase = true) -> DownloadCategory.VIDEO
        else -> DownloadCategory.FILE
      }
    }

    fun defaultMime(category: DownloadCategory): String =
      when (category) {
        DownloadCategory.IMAGE -> "image/*"
        DownloadCategory.GIF -> "image/gif"
        DownloadCategory.VOICE -> "audio/mp4"
        DownloadCategory.VIDEO -> "video/*"
        DownloadCategory.FILE -> "application/octet-stream"
      }

    fun sanitizeFileName(raw: String?, category: DownloadCategory, url: String): String {
      val baseFromRaw = raw?.trim().orEmpty()
      val baseFromUrl =
        runCatching {
          Uri.parse(url).lastPathSegment?.substringAfterLast('/')?.trim().orEmpty()
        }.getOrDefault("")
      val picked =
        when {
          baseFromRaw.isNotBlank() -> baseFromRaw
          baseFromUrl.isNotBlank() -> baseFromUrl
          else ->
            when (category) {
              DownloadCategory.IMAGE -> "image.jpg"
              DownloadCategory.GIF -> "animation.gif"
              DownloadCategory.VOICE -> "voice.m4a"
              DownloadCategory.VIDEO -> "video.mp4"
              DownloadCategory.FILE -> "file.bin"
            }
        }
      return picked.replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_").take(120)
    }
  }
}
