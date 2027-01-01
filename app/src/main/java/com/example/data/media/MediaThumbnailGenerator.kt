package com.example.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

data class MediaPreviewMeta(
  val thumbDataUri: String? = null,
  val width: Int? = null,
  val height: Int? = null,
)

/**
 * Generates lightweight (~0.4-1.2 KB) JPEG micro-thumbnails (max edge 24px)
 * and extracts true display dimensions (accounting for EXIF / video rotation)
 * so receivers get instant Telegram-style blurred previews with zero extra
 * network fetch before downloading the full media file.
 */
object MediaThumbnailGenerator {
  private const val TARGET_THUMB_EDGE_PX = 24
  private const val JPEG_QUALITY = 42
  private const val MAX_ENCODED_BYTES = 4096
  private const val BACKDROP_COLOR = 0xFF121A26.toInt()

  fun extractFromUri(
    context: Context,
    uri: Uri,
    isVideo: Boolean,
  ): MediaPreviewMeta {
    return runCatching {
      if (isVideo) extractVideoMeta(context, uri) else extractImageMeta(context, uri)
    }.getOrDefault(MediaPreviewMeta())
  }

  fun extractFromFile(
    file: File,
    isVideo: Boolean,
  ): MediaPreviewMeta {
    if (!file.exists() || file.length() <= 0L) return MediaPreviewMeta()
    return runCatching {
      if (isVideo) extractVideoMetaFromFile(file) else extractImageMetaFromFile(file)
    }.getOrDefault(MediaPreviewMeta())
  }

  private fun extractImageMeta(context: Context, uri: Uri): MediaPreviewMeta {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { stream ->
      BitmapFactory.decodeStream(stream, null, bounds)
    }
    var origW = bounds.outWidth
    var origH = bounds.outHeight
    if (origW <= 0 || origH <= 0) return MediaPreviewMeta()

    val rotationDeg = readExifRotation(context, uri)
    if (rotationDeg == 90 || rotationDeg == 270) {
      val tmp = origW
      origW = origH
      origH = tmp
    }

    var sampleSize = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sampleSize * 2) >= 64) {
      sampleSize *= 2
    }

    val decodeOpts =
      BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }
    val rawBitmap =
      resolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOpts)
      } ?: return MediaPreviewMeta(width = origW, height = origH)

    val rotated =
      if (rotationDeg != 0) {
        try {
          val matrix = Matrix().apply { postRotate(rotationDeg.toFloat()) }
          val r = Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
          if (r !== rawBitmap) rawBitmap.recycle()
          r
        } catch (t: Throwable) {
          if (!rawBitmap.isRecycled) rawBitmap.recycle()
          throw t
        }
      } else {
        rawBitmap
      }

    val thumb = encodeMicroThumb(rotated)
    return MediaPreviewMeta(
      thumbDataUri = thumb,
      width = origW,
      height = origH,
    )
  }

  private fun extractImageMetaFromFile(file: File): MediaPreviewMeta {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    var origW = bounds.outWidth
    var origH = bounds.outHeight
    if (origW <= 0 || origH <= 0) return MediaPreviewMeta()

    val rotationDeg = readExifRotationFromFile(file)
    if (rotationDeg == 90 || rotationDeg == 270) {
      val tmp = origW
      origW = origH
      origH = tmp
    }

    var sampleSize = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sampleSize * 2) >= 64) {
      sampleSize *= 2
    }

    val decodeOpts =
      BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }
    val rawBitmap =
      BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
        ?: return MediaPreviewMeta(width = origW, height = origH)

    val rotated =
      if (rotationDeg != 0) {
        try {
          val matrix = Matrix().apply { postRotate(rotationDeg.toFloat()) }
          val r = Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
          if (r !== rawBitmap) rawBitmap.recycle()
          r
        } catch (t: Throwable) {
          if (!rawBitmap.isRecycled) rawBitmap.recycle()
          throw t
        }
      } else {
        rawBitmap
      }

    val thumb = encodeMicroThumb(rotated)
    return MediaPreviewMeta(
      thumbDataUri = thumb,
      width = origW,
      height = origH,
    )
  }

  private fun extractVideoMeta(context: Context, uri: Uri): MediaPreviewMeta {
    val retriever = MediaMetadataRetriever()
    return try {
      retriever.setDataSource(context, uri)
      extractVideoMetaFromRetriever(retriever)
    } finally {
      runCatching { retriever.release() }
    }
  }

  private fun extractVideoMetaFromFile(file: File): MediaPreviewMeta {
    val retriever = MediaMetadataRetriever()
    return try {
      retriever.setDataSource(file.absolutePath)
      extractVideoMetaFromRetriever(retriever)
    } finally {
      runCatching { retriever.release() }
    }
  }

  private fun extractVideoMetaFromRetriever(retriever: MediaMetadataRetriever): MediaPreviewMeta {
    var origW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
    var origH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
    val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
    if (rot == 90 || rot == 270) {
      val tmp = origW
      origW = origH
      origH = tmp
    }
    val frame =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        runCatching {
          retriever.getScaledFrameAtTime(200_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 160, 160)
        }.getOrNull()
          ?: runCatching {
            retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST, 160, 160)
          }.getOrNull()
          ?: runCatching { retriever.getFrameAtTime(-1L) }.getOrNull()
      } else {
        runCatching { retriever.getFrameAtTime(200_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) }.getOrNull()
          ?: runCatching { retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST) }.getOrNull()
          ?: runCatching { retriever.getFrameAtTime(-1L) }.getOrNull()
      }
    if ((origW <= 0 || origH <= 0) && frame != null && !frame.isRecycled) {
      origW = frame.width
      origH = frame.height
    }
    val thumb = frame?.let { encodeMicroThumb(it) }
    return MediaPreviewMeta(
      thumbDataUri = thumb,
      width = origW.takeIf { it > 0 },
      height = origH.takeIf { it > 0 },
    )
  }

  private fun readExifRotationFromFile(file: File): Int {
    return runCatching {
      when (
        ExifInterface(file.absolutePath).getAttributeInt(
          ExifInterface.TAG_ORIENTATION,
          ExifInterface.ORIENTATION_NORMAL,
        )
      ) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90
        ExifInterface.ORIENTATION_ROTATE_180 -> 180
        ExifInterface.ORIENTATION_ROTATE_270 -> 270
        else -> 0
      }
    }.getOrDefault(0)
  }

  private fun encodeMicroThumb(source: Bitmap): String? {
    var scaled: Bitmap? = null
    var flattened: Bitmap? = null
    return try {
      val srcW = source.width
      val srcH = source.height
      if (srcW <= 0 || srcH <= 0) return null

      val maxEdge = max(srcW, srcH)
      val scale =
        if (maxEdge > TARGET_THUMB_EDGE_PX) TARGET_THUMB_EDGE_PX.toFloat() / maxEdge.toFloat()
        else 1f
      val tw = (srcW * scale).roundToInt().coerceAtLeast(1)
      val th = (srcH * scale).roundToInt().coerceAtLeast(1)

      scaled =
        if (tw == srcW && th == srcH) source
        else Bitmap.createScaledBitmap(source, tw, th, true)

      flattened = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(flattened)
      canvas.drawColor(Color.rgb(Color.red(BACKDROP_COLOR), Color.green(BACKDROP_COLOR), Color.blue(BACKDROP_COLOR)))
      canvas.drawBitmap(scaled, 0f, 0f, null)

      val out = ByteArrayOutputStream(1536)
      val ok = flattened.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
      if (!ok) return null
      val bytes = out.toByteArray()
      if (bytes.isEmpty() || bytes.size > MAX_ENCODED_BYTES) return null
      "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
    } catch (_: Throwable) {
      null
    } finally {
      if (scaled != null && scaled !== source && !scaled.isRecycled) scaled.recycle()
      if (!source.isRecycled) source.recycle()
      if (flattened != null && !flattened.isRecycled) flattened.recycle()
    }
  }

  private fun readExifRotation(context: Context, uri: Uri): Int {
    return runCatching {
      context.contentResolver.openInputStream(uri)?.use { stream ->
        when (
          ExifInterface(stream).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
          )
        ) {
          ExifInterface.ORIENTATION_ROTATE_90 -> 90
          ExifInterface.ORIENTATION_ROTATE_180 -> 180
          ExifInterface.ORIENTATION_ROTATE_270 -> 270
          else -> 0
        }
      } ?: 0
    }.getOrDefault(0)
  }
}
