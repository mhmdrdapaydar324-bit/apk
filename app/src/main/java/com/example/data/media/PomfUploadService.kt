package com.example.data.media

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.example.data.remote.NetworkModule
import com.example.util.Formatters
import com.squareup.moshi.JsonClass
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okio.BufferedSink

sealed interface PomfValidationResult {
  data class Allowed(val extension: String) : PomfValidationResult
  data class Warning(val extension: String, val message: String) : PomfValidationResult
  data class Rejected(val message: String) : PomfValidationResult
}

sealed interface PomfUploadResult {
  data class Success(
    val url: String,
    val filename: String,
    val sizeBytes: Long,
    val messageType: String,
    val mimeType: String?,
  ) : PomfUploadResult

  data class Error(val message: String, val code: Int? = null) : PomfUploadResult
}

data class SelectedLocalFileInfo(
  val uri: Uri,
  val displayName: String,
  val sizeBytes: Long,
  val mimeType: String?,
  val extension: String,
  val validation: PomfValidationResult,
)

@JsonClass(generateAdapter = true)
internal data class PomfFileItem(
  val url: String? = null,
  val name: String? = null,
  val size: Long? = null,
)

@JsonClass(generateAdapter = true)
internal data class PomfResponse(
  val success: Boolean = false,
  val files: List<PomfFileItem>? = null,
  val errorcode: Int? = null,
  val description: String? = null,
)

class PomfUploadService {
  private val responseAdapter = NetworkModule.moshi.adapter(PomfResponse::class.java)

  // Dedicated client without BODY logging so large uploads never cause OOM.
  private val client: OkHttpClient =
    OkHttpClient.Builder()
      .followRedirects(true)
      .followSslRedirects(true)
      .retryOnConnectionFailure(true)
      .connectTimeout(25, TimeUnit.SECONDS)
      .writeTimeout(300, TimeUnit.SECONDS)
      .readTimeout(300, TimeUnit.SECONDS)
      .callTimeout(360, TimeUnit.SECONDS)
      .build()

  fun inspectUri(context: Context, uri: Uri): SelectedLocalFileInfo {
    val resolver = context.contentResolver
    val rawMime = resolver.getType(uri)?.takeIf { it.isNotBlank() }
    var displayName: String? = null
    var sizeBytes = -1L

    runCatching {
      resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
          val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (nameIdx >= 0 && !c.isNull(nameIdx)) {
            displayName = c.getString(nameIdx)
          }
          val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
          if (sizeIdx >= 0 && !c.isNull(sizeIdx)) {
            sizeBytes = c.getLong(sizeIdx)
          }
        }
      }
    }

    if (sizeBytes <= 0L) {
      sizeBytes = runCatching {
        resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
      }.getOrDefault(-1L)
    }

    var safeName =
      displayName?.trim()?.takeIf { it.isNotEmpty() }
        ?: uri.lastPathSegment?.substringAfterLast('/')?.trim()?.takeIf { it.isNotEmpty() }
        ?: "file"

    if (safeName.substringAfterLast('.', "").isBlank() && rawMime != null) {
      val guessedExt = MimeTypeMap.getSingleton().getExtensionFromMimeType(rawMime)?.lowercase(Locale.US)
      if (!guessedExt.isNullOrBlank()) {
        safeName = "$safeName.$guessedExt"
      }
    }

    val ext = safeName.substringAfterLast('.', "").lowercase(Locale.US).trim()
    val effectiveSize = if (sizeBytes > 0L) sizeBytes else 0L
    val validation =
      if (sizeBytes < 0L) {
        // Unknown size from some cloud providers; check extension rules only.
        validateExtension(ext)
      } else {
        validateFile(safeName, effectiveSize)
      }

    return SelectedLocalFileInfo(
      uri = uri,
      displayName = safeName,
      sizeBytes = effectiveSize,
      mimeType = rawMime ?: guessMimeType(ext),
      extension = ext,
      validation = validation,
    )
  }

  suspend fun uploadUri(
    context: Context,
    uri: Uri,
    isVoice: Boolean = false,
    onProgress: (Float) -> Unit = {},
  ): PomfUploadResult = withContext(Dispatchers.IO) {
    val info = inspectUri(context, uri)
    if (info.validation is PomfValidationResult.Rejected) {
      return@withContext PomfUploadResult.Error(info.validation.message)
    }
    if (info.sizeBytes <= 0L) {
      // Fallback: stream check to verify non-empty and read exact length if provider omitted SIZE.
      val tempFile = copyUriToTempFile(context, uri, info.displayName)
        ?: return@withContext PomfUploadResult.Error("خواندن فایل انتخاب‌شده امکان‌پذیر نبود.")
      return@withContext try {
        uploadFile(
          file = tempFile,
          displayName = info.displayName,
          mimeType = info.mimeType,
          isVoice = isVoice,
          onProgress = onProgress,
        )
      } finally {
        runCatching { tempFile.delete() }
      }
    }

    val resolver = context.contentResolver
    val body =
      StreamingProgressRequestBody(
        contentType = (info.mimeType ?: "application/octet-stream").toMediaTypeOrNull(),
        totalBytes = info.sizeBytes,
        openStream = { resolver.openInputStream(uri) },
        onProgress = onProgress,
      )
    executeUpload(
      displayName = info.displayName,
      sizeBytes = info.sizeBytes,
      mimeType = info.mimeType,
      isVoice = isVoice,
      fileBody = body,
    )
  }

  suspend fun uploadFile(
    file: File,
    displayName: String = file.name,
    mimeType: String? = null,
    isVoice: Boolean = false,
    onProgress: (Float) -> Unit = {},
  ): PomfUploadResult = withContext(Dispatchers.IO) {
    if (!file.exists() || !file.canRead()) {
      return@withContext PomfUploadResult.Error("فایل انتخاب‌شده در دسترس نیست.")
    }
    val sizeBytes = file.length()
    val validation = validateFile(displayName, sizeBytes)
    if (validation is PomfValidationResult.Rejected) {
      return@withContext PomfUploadResult.Error(validation.message)
    }
    val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
    val resolvedMime = mimeType ?: guessMimeType(ext) ?: "application/octet-stream"
    val body =
      StreamingProgressRequestBody(
        contentType = resolvedMime.toMediaTypeOrNull(),
        totalBytes = sizeBytes,
        openStream = { FileInputStream(file) },
        onProgress = onProgress,
      )
    executeUpload(
      displayName = displayName,
      sizeBytes = sizeBytes,
      mimeType = resolvedMime,
      isVoice = isVoice,
      fileBody = body,
    )
  }

  private fun copyUriToTempFile(context: Context, uri: Uri, displayName: String): File? {
    return runCatching {
      val dir = File(context.cacheDir, "cardinal_temp").apply { mkdirs() }
      val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US).takeIf { it.isNotBlank() }
      val temp = File(dir, "upload_${System.currentTimeMillis()}${if (ext != null) ".$ext" else ""}")
      val input = context.contentResolver.openInputStream(uri) ?: return null
      input.use { src ->
        temp.outputStream().use { dst ->
          val buf = ByteArray(64 * 1024)
          var total = 0L
          while (true) {
            val read = src.read(buf)
            if (read <= 0) break
            total += read
            if (total > MAX_UPLOAD_BYTES) {
              temp.delete()
              return null
            }
            dst.write(buf, 0, read)
          }
          dst.flush()
        }
      }
      temp
    }.getOrNull()
  }

  private suspend fun executeUpload(
    displayName: String,
    sizeBytes: Long,
    mimeType: String?,
    isVoice: Boolean,
    fileBody: RequestBody,
  ): PomfUploadResult = suspendCancellableCoroutine { cont ->
    val safeName = displayName.replace("\"", "_").ifBlank { "file" }
    val multipart =
      MultipartBody.Builder()
        .setType(MultipartBody.FORM)
        .addFormDataPart(MULTIPART_FIELD, safeName, fileBody)
        .build()

    val request =
      Request.Builder()
        .url(UPLOAD_ENDPOINT)
        .header("User-Agent", USER_AGENT)
        .header("Referer", BASE_URL)
        .header("Accept", "application/json")
        .post(multipart)
        .build()

    val call = client.newCall(request)
    cont.invokeOnCancellation { runCatching { call.cancel() } }

    call.enqueue(
      object : Callback {
        override fun onFailure(call: Call, e: IOException) {
          if (!cont.isActive) return
          if (call.isCanceled()) {
            cont.resume(PomfUploadResult.Error("آپلود لغو شد."))
          } else {
            cont.resume(
              PomfUploadResult.Error(
                "خطا در اتصال به سرور pomf.lain.la: ${e.localizedMessage ?: "اتصال برقرار نشد."}"
              )
            )
          }
        }

        override fun onResponse(call: Call, response: Response) {
          response.use { res ->
            if (!cont.isActive) return
            val httpCode = res.code
            val rawBody = runCatching { res.body?.string().orEmpty() }.getOrDefault("")
            if (httpCode == 429) {
              cont.resume(
                PomfUploadResult.Error(
                  "خطای ۴۲۹: سرور pomf.lain.la به دلیل تعداد زیاد درخواست موقتاً محدود کرده است. کمی صبر کنید و دوباره امتحان کنید.",
                  code = 429,
                )
              )
              return
            }
            if (httpCode == 403) {
              cont.resume(
                PomfUploadResult.Error(
                  "خطای ۴۰۳: دسترسی آپلود توسط سرور pomf.lain.la رد شد.",
                  code = 403,
                )
              )
              return
            }
            val parsed = runCatching { responseAdapter.fromJson(rawBody) }.getOrNull()
            if (res.isSuccessful && parsed?.success == true) {
              val first = parsed.files?.firstOrNull()
              val rawUrl = first?.url?.trim().orEmpty()
              if (rawUrl.isBlank()) {
                cont.resume(
                  PomfUploadResult.Error("پاسخ سرور فاقد لینک فایل آپلودشده بود.", code = httpCode)
                )
                return
              }
              val finalUrl =
                if (rawUrl.startsWith("http://", true) || rawUrl.startsWith("https://", true)) {
                  rawUrl
                } else {
                  BASE_URL + rawUrl.trimStart('/')
                }
              val finalName = first?.name?.takeIf { it.isNotBlank() } ?: displayName
              val finalSize = first?.size?.takeIf { it > 0L } ?: sizeBytes
              val ext = finalName.substringAfterLast('.', "").lowercase(Locale.US)
              val msgType = resolveMessageType(ext, isVoice)
              cont.resume(
                PomfUploadResult.Success(
                  url = finalUrl,
                  filename = finalName,
                  sizeBytes = finalSize,
                  messageType = msgType,
                  mimeType = mimeType ?: guessMimeType(ext),
                )
              )
            } else {
              val desc = parsed?.description?.takeIf { it.isNotBlank() }
              val errCode = parsed?.errorcode ?: httpCode
              val message =
                when (errCode) {
                  429 ->
                    "خطای ۴۲۹: سرور pomf.lain.la به دلیل تعداد زیاد درخواست موقتاً محدود کرده است. کمی صبر کنید و دوباره امتحان کنید."
                  403 -> "خطای ۴۰۳: دسترسی آپلود توسط سرور pomf.lain.la رد شد."
                  else ->
                    if (desc != null) "خطای آپلود (${Formatters.formatInt(errCode)}): $desc"
                    else "آپلود ناموفق بود (کد ${Formatters.formatInt(errCode)})."
                }
              cont.resume(PomfUploadResult.Error(message, code = errCode))
            }
          }
        }
      }
    )
  }

  private class StreamingProgressRequestBody(
    private val contentType: MediaType?,
    private val totalBytes: Long,
    private val openStream: () -> InputStream?,
    private val onProgress: (Float) -> Unit,
  ) : RequestBody() {
    override fun contentType(): MediaType? = contentType
    override fun contentLength(): Long = if (totalBytes > 0L) totalBytes else -1L

    override fun writeTo(sink: BufferedSink) {
      val input = openStream() ?: throw IOException("Unable to open input stream for upload")
      val buffer = ByteArray(64 * 1024)
      var written = 0L
      var lastEmitMs = 0L
      var lastPercent = -1
      input.use { src ->
        while (true) {
          val read = src.read(buffer)
          if (read <= 0) break
          sink.write(buffer, 0, read)
          written += read
          if (totalBytes > 0L) {
            val frac = (written.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            val pct = (frac * 100f).toInt()
            val now = SystemClock.elapsedRealtime()
            if (pct != lastPercent && (now - lastEmitMs >= 50L || pct == 100)) {
              lastPercent = pct
              lastEmitMs = now
              onProgress(frac)
            }
          }
        }
      }
      if (totalBytes > 0L && lastPercent < 100) {
        onProgress(1f)
      }
    }
  }

  companion object {
    const val UPLOAD_ENDPOINT = "https://pomf.lain.la/upload.php"
    const val BASE_URL = "https://pomf.lain.la/"
    const val MULTIPART_FIELD = "files[]"
    const val MAX_UPLOAD_BYTES = 1_073_741_824L // 1 GiB
    private const val USER_AGENT =
      "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"

    private val IMAGE_EXTENSIONS =
      setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "ico", "tif", "tiff", "avif", "heic")
    private val VIDEO_EXTENSIONS =
      setOf("mp4", "webm", "mov", "mkv", "avi", "m4v", "3gp", "wmv", "mpg", "mpeg", "flv")

    val ALLOWED_EXTENSIONS: Set<String> =
      setOf(
        // Images
        "png", "jpg", "jpeg", "gif", "webp", "bmp", "ico", "tif", "tiff", "avif", "heic",
        // Video
        "mp4", "webm", "mov", "mkv", "avi", "m4v", "3gp", "wmv", "mpg", "mpeg", "flv",
        // Audio & Voice
        "mp3", "wav", "ogg", "flac", "m4a", "opus", "aac", "mid", "midi",
        // Documents & Data
        "pdf", "txt", "md", "csv", "json", "xml", "ppt", "pptx", "odt", "ods", "rtf",
        "epub", "mobi", "azw3", "log", "yaml", "yml", "toml", "ini",
        // Archives & Disk Images
        "7z", "tar", "gz", "bz2", "xz", "iso", "dmg", "bin", "torrent",
        // Fonts, Design, 3D, DB & Code
        "ttf", "otf", "woff", "woff2", "psd", "blend", "obj", "stl",
        "sqlite3", "db", "asp", "c", "cpp", "go", "rs", "lua",
      )

    val BLOCKED_EXTENSIONS: Set<String> =
      setOf(
        "svg",
        "doc", "docx", "xls", "xlsx",
        "zip", "rar",
        "html", "htm", "xhtml", "php", "jsp",
        "js", "css", "py", "sh", "bat", "java",
        "exe", "dll", "jar", "scr", "msi", "apk", "deb",
        "dat", "ts",
      )

    fun validateFile(filename: String, sizeBytes: Long): PomfValidationResult {
      if (sizeBytes <= 0L) {
        return PomfValidationResult.Rejected("فایل انتخاب‌شده خالی است.")
      }
      if (sizeBytes > MAX_UPLOAD_BYTES) {
        val formatted = Formatters.formatFileSize(sizeBytes)
        return PomfValidationResult.Rejected(
          "حجم فایل ($formatted) بیش از سقف مجاز ۱ گیگابایت سرویس pomf.lain.la است."
        )
      }
      val ext = filename.substringAfterLast('.', "").lowercase(Locale.US).trim()
      return validateExtension(ext)
    }

    fun validateExtension(extRaw: String): PomfValidationResult {
      val ext = extRaw.lowercase(Locale.US).trim().removePrefix(".")
      if (ext.isEmpty()) {
        return PomfValidationResult.Rejected(
          "فایل پسوند ندارد؛ سرویس آپلود فایل‌های بدون پسوند را قبول نمی‌کند."
        )
      }
      if (ext in BLOCKED_EXTENSIONS) {
        return PomfValidationResult.Rejected(
          "پسوند .$ext روی سرور pomf.lain.la مجاز نیست و رد می‌شود. برای اسناد یا فایل‌های فشرده از .pdf یا .7z استفاده کنید."
        )
      }
      if (ext !in ALLOWED_EXTENSIONS) {
        return PomfValidationResult.Warning(
          extension = ext,
          message =
            "پسوند .$ext در فهرست پسوندهای تست‌شده نیست، اما می‌توانید آپلود آن را امتحان کنید.",
        )
      }
      return PomfValidationResult.Allowed(ext)
    }

    fun resolveMessageType(extRaw: String, isVoice: Boolean): String {
      if (isVoice) return "voice_link"
      val ext = extRaw.lowercase(Locale.US).trim().removePrefix(".")
      return when {
        ext in IMAGE_EXTENSIONS -> "image_link"
        ext in VIDEO_EXTENSIONS -> "video_link"
        else -> "file_link"
      }
    }

    fun guessMimeType(extRaw: String): String? {
      val ext = extRaw.lowercase(Locale.US).trim().removePrefix(".")
      if (ext.isEmpty()) return null
      return when (ext) {
        "m4a" -> "audio/mp4"
        "opus" -> "audio/opus"
        "ogg" -> "audio/ogg"
        "7z" -> "application/x-7z-compressed"
        "md" -> "text/markdown"
        else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
      }
    }
  }
}
