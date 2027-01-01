package com.example.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AvatarUploadResult(
  val url: String,
  val sizeBytes: Long,
)

sealed interface AvatarUploadState {
  data class Success(val result: AvatarUploadResult) : AvatarUploadState
  data class Error(val message: String) : AvatarUploadState
}

object AvatarUploadHelper {
  private const val MAX_DIMENSION_PX = 640
  private const val JPEG_QUALITY = 85
  private const val MAX_GIF_BYTES = 1_572_864L // 1.5 MiB

  private val uploadService = PomfUploadService()

  suspend fun uploadAvatar(
    context: Context,
    uri: Uri,
    onProgress: (Float) -> Unit = {},
  ): AvatarUploadState = withContext(Dispatchers.IO) {
    val info = uploadService.inspectUri(context, uri)
    val isGif =
      info.mimeType.equals("image/gif", ignoreCase = true) ||
        info.extension.equals("gif", ignoreCase = true)

    if (isGif) {
      if (info.sizeBytes > MAX_GIF_BYTES) {
        return@withContext AvatarUploadState.Error(
          "حجم تصویر متحرک باید کمتر از ۱.۵ مگابایت باشد."
        )
      }
      return@withContext when (
        val res = uploadService.uploadUri(context, uri, isVoice = false, onProgress = onProgress)
      ) {
        is PomfUploadResult.Success ->
          AvatarUploadState.Success(AvatarUploadResult(url = res.url, sizeBytes = res.sizeBytes))
        is PomfUploadResult.Error -> AvatarUploadState.Error(res.message)
      }
    }

    val tempDir = File(context.cacheDir, "avatar_uploads").apply { mkdirs() }
    val tempFile = File(tempDir, "avatar_${System.currentTimeMillis()}.jpg")
    try {
      val compressed = compressImageToJpeg(context, uri, tempFile)
      if (!compressed || !tempFile.exists() || tempFile.length() <= 0L) {
        return@withContext AvatarUploadState.Error(
          "پردازش تصویر انتخاب‌شده امکان‌پذیر نبود. لطفاً تصویر دیگری انتخاب کنید."
        )
      }
      val finalSize = tempFile.length()
      when (
        val res =
          uploadService.uploadFile(
            file = tempFile,
            displayName = tempFile.name,
            mimeType = "image/jpeg",
            isVoice = false,
            onProgress = onProgress,
          )
      ) {
        is PomfUploadResult.Success ->
          AvatarUploadState.Success(
            AvatarUploadResult(url = res.url, sizeBytes = if (res.sizeBytes > 0L) res.sizeBytes else finalSize)
          )
        is PomfUploadResult.Error -> AvatarUploadState.Error(res.message)
      }
    } catch (_: OutOfMemoryError) {
      AvatarUploadState.Error("حافظه دستگاه برای پردازش این تصویر کافی نبود.")
    } catch (_: Exception) {
      AvatarUploadState.Error("بارگذاری تصویر انجام نشد. لطفاً دوباره تلاش کنید.")
    } finally {
      runCatching { tempFile.delete() }
    }
  }

  private fun compressImageToJpeg(context: Context, uri: Uri, outputFile: File): Boolean {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { stream ->
      BitmapFactory.decodeStream(stream, null, bounds)
    } ?: return false

    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false

    var sampleSize = 1
    var largest = max(bounds.outWidth, bounds.outHeight)
    while (largest / sampleSize > MAX_DIMENSION_PX * 2) {
      sampleSize *= 2
    }

    val decodeOptions =
      BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }
    val decoded =
      resolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOptions)
      } ?: return false

    val orientation = readExifOrientation(context, uri)
    var transformed: Bitmap? = null
    return try {
      val result = applyExifAndScale(decoded, orientation)
      transformed = result
      if (result !== decoded && !decoded.isRecycled) {
        decoded.recycle()
      }
      FileOutputStream(outputFile).use { fos ->
        result.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, fos)
        fos.flush()
      }
      true
    } finally {
      if (transformed != null && !transformed.isRecycled) {
        transformed.recycle()
      }
      if (decoded !== transformed && !decoded.isRecycled) {
        decoded.recycle()
      }
    }
  }

  private fun readExifOrientation(context: Context, uri: Uri): Int {
    return runCatching {
      context.contentResolver.openInputStream(uri)?.use { stream ->
        ExifInterface(stream).getAttributeInt(
          ExifInterface.TAG_ORIENTATION,
          ExifInterface.ORIENTATION_NORMAL,
        )
      } ?: ExifInterface.ORIENTATION_NORMAL
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
  }

  private fun applyExifAndScale(src: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    var swapDims = false
    when (orientation) {
      ExifInterface.ORIENTATION_ROTATE_90 -> {
        matrix.postRotate(90f)
        swapDims = true
      }
      ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
      ExifInterface.ORIENTATION_ROTATE_270 -> {
        matrix.postRotate(270f)
        swapDims = true
      }
      ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
      ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
      ExifInterface.ORIENTATION_TRANSPOSE -> {
        matrix.postRotate(90f)
        matrix.postScale(-1f, 1f)
        swapDims = true
      }
      ExifInterface.ORIENTATION_TRANSVERSE -> {
        matrix.postRotate(270f)
        matrix.postScale(-1f, 1f)
        swapDims = true
      }
    }

    val effectiveW = if (swapDims) src.height else src.width
    val effectiveH = if (swapDims) src.width else src.height
    val longest = max(effectiveW, effectiveH)
    if (longest > MAX_DIMENSION_PX) {
      val scale = MAX_DIMENSION_PX.toFloat() / longest.toFloat()
      matrix.postScale(scale, scale)
    }

    return if (matrix.isIdentity) {
      src
    } else {
      runCatching {
        Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
      }.getOrElse {
        val ratio = MAX_DIMENSION_PX.toFloat() / max(src.width, src.height).toFloat()
        if (ratio < 1f) {
          Bitmap.createScaledBitmap(
            src,
            (src.width * ratio).roundToInt().coerceAtLeast(1),
            (src.height * ratio).roundToInt().coerceAtLeast(1),
            true,
          )
        } else {
          src
        }
      }
    }
  }
}
