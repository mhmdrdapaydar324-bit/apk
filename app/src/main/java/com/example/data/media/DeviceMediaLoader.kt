package com.example.data.media

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DeviceVisualMediaItem(
  val id: Long,
  val uri: Uri,
  val displayName: String,
  val mimeType: String,
  val sizeBytes: Long,
  val dateAddedSec: Long,
  val isVideo: Boolean,
  val durationMs: Long = 0L,
)

data class DeviceAudioItem(
  val id: Long,
  val uri: Uri,
  val title: String,
  val artist: String,
  val displayName: String,
  val mimeType: String,
  val sizeBytes: Long,
  val durationMs: Long,
)

data class VisualMediaPage(
  val items: List<DeviceVisualMediaItem>,
  val nextImageOffset: Int,
  val nextVideoOffset: Int,
  val hasMore: Boolean,
)

object DeviceMediaLoader {
  fun hasVisualMediaPermission(context: Context): Boolean {
    return when {
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) ==
          PackageManager.PERMISSION_GRANTED ||
          ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) ==
          PackageManager.PERMISSION_GRANTED ||
          ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
          ) == PackageManager.PERMISSION_GRANTED
      }
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) ==
          PackageManager.PERMISSION_GRANTED ||
          ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) ==
          PackageManager.PERMISSION_GRANTED
      }
      else -> {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
          PackageManager.PERMISSION_GRANTED
      }
    }
  }

  fun hasLimitedVisualAccessOnly(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
    val fullImages =
      ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) ==
        PackageManager.PERMISSION_GRANTED
    val fullVideo =
      ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) ==
        PackageManager.PERMISSION_GRANTED
    val selected =
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
      ) == PackageManager.PERMISSION_GRANTED
    return selected && !fullImages && !fullVideo
  }

  fun visualMediaPermissionsToRequest(): Array<String> =
    when {
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
        arrayOf(
          Manifest.permission.READ_MEDIA_IMAGES,
          Manifest.permission.READ_MEDIA_VIDEO,
          Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
        arrayOf(
          Manifest.permission.READ_MEDIA_IMAGES,
          Manifest.permission.READ_MEDIA_VIDEO,
        )
      else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

  fun hasAudioPermission(context: Context): Boolean {
    val perm = audioPermissionToRequest()
    return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
  }

  fun audioPermissionToRequest(): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      Manifest.permission.READ_MEDIA_AUDIO
    } else {
      Manifest.permission.READ_EXTERNAL_STORAGE
    }

  suspend fun loadVisualMediaPage(
    context: Context,
    pageSize: Int = 90,
    imageOffset: Int = 0,
    videoOffset: Int = 0,
  ): VisualMediaPage = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val fetchPerType = pageSize + 1
    val images = ArrayList<DeviceVisualMediaItem>(fetchPerType)
    val videos = ArrayList<DeviceVisualMediaItem>(fetchPerType)
    var moreImagesInStore = false
    var moreVideosInStore = false

    runCatching {
      val imageProjection =
        arrayOf(
          MediaStore.Images.Media._ID,
          MediaStore.Images.Media.DISPLAY_NAME,
          MediaStore.Images.Media.MIME_TYPE,
          MediaStore.Images.Media.SIZE,
          MediaStore.Images.Media.DATE_ADDED,
        )
      resolver
        .query(
          MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
          imageProjection,
          null,
          null,
          "${MediaStore.Images.Media.DATE_ADDED} DESC, ${MediaStore.Images.Media._ID} DESC",
        )
        ?.use { cursor ->
          val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
          val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
          val mimeCol = cursor.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)
          val sizeCol = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
          val dateCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
          val startPos = imageOffset - 1
          val canStart = if (startPos < 0) true else cursor.moveToPosition(startPos)
          if (canStart) {
            var count = 0
            while (cursor.moveToNext()) {
              if (count >= pageSize) {
                moreImagesInStore = true
                break
              }
              val id = cursor.getLong(idCol)
              val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
              val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else "image_$id.jpg"
              val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else "image/jpeg"
              val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
              val dateAdded = if (dateCol >= 0) cursor.getLong(dateCol) else 0L
              images.add(
                DeviceVisualMediaItem(
                  id = id,
                  uri = uri,
                  displayName = name.ifBlank { "image_$id.jpg" },
                  mimeType = mime.ifBlank { "image/jpeg" },
                  sizeBytes = size,
                  dateAddedSec = dateAdded,
                  isVideo = false,
                  durationMs = 0L,
                )
              )
              count++
            }
          }
        }
    }

    runCatching {
      val videoProjection =
        arrayOf(
          MediaStore.Video.Media._ID,
          MediaStore.Video.Media.DISPLAY_NAME,
          MediaStore.Video.Media.MIME_TYPE,
          MediaStore.Video.Media.SIZE,
          MediaStore.Video.Media.DATE_ADDED,
          MediaStore.Video.Media.DURATION,
        )
      resolver
        .query(
          MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
          videoProjection,
          null,
          null,
          "${MediaStore.Video.Media.DATE_ADDED} DESC, ${MediaStore.Video.Media._ID} DESC",
        )
        ?.use { cursor ->
          val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
          val nameCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
          val mimeCol = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
          val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
          val dateCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
          val durCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
          val startPos = videoOffset - 1
          val canStart = if (startPos < 0) true else cursor.moveToPosition(startPos)
          if (canStart) {
            var count = 0
            while (cursor.moveToNext()) {
              if (count >= pageSize) {
                moreVideosInStore = true
                break
              }
              val id = cursor.getLong(idCol)
              val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
              val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else "video_$id.mp4"
              val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else "video/mp4"
              val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
              val dateAdded = if (dateCol >= 0) cursor.getLong(dateCol) else 0L
              val duration = if (durCol >= 0) cursor.getLong(durCol) else 0L
              videos.add(
                DeviceVisualMediaItem(
                  id = -id - 1L, // Avoid key collision with image IDs
                  uri = uri,
                  displayName = name.ifBlank { "video_$id.mp4" },
                  mimeType = mime.ifBlank { "video/mp4" },
                  sizeBytes = size,
                  dateAddedSec = dateAdded,
                  isVideo = true,
                  durationMs = duration.coerceAtLeast(0L),
                )
              )
              count++
            }
          }
        }
    }

    // Two-way merge sorted by dateAddedSec DESC so next offsets advance strictly by emitted rows
    val merged = ArrayList<DeviceVisualMediaItem>(pageSize)
    var imgIdx = 0
    var vidIdx = 0
    while (merged.size < pageSize && (imgIdx < images.size || vidIdx < videos.size)) {
      val takeImage =
        when {
          imgIdx >= images.size -> false
          vidIdx >= videos.size -> true
          images[imgIdx].dateAddedSec >= videos[vidIdx].dateAddedSec -> true
          else -> false
        }
      if (takeImage) {
        merged.add(images[imgIdx++])
      } else {
        merged.add(videos[vidIdx++])
      }
    }

    val hasMore =
      imgIdx < images.size || vidIdx < videos.size || moreImagesInStore || moreVideosInStore

    VisualMediaPage(
      items = merged,
      nextImageOffset = imageOffset + imgIdx,
      nextVideoOffset = videoOffset + vidIdx,
      hasMore = hasMore,
    )
  }

  suspend fun loadRecentVisualMedia(
    context: Context,
    limit: Int = 120,
  ): List<DeviceVisualMediaItem> = loadVisualMediaPage(context, pageSize = limit).items

  suspend fun loadAudioFiles(
    context: Context,
    limit: Int = 100,
  ): List<DeviceAudioItem> = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val items = ArrayList<DeviceAudioItem>(limit.coerceAtMost(120))
    runCatching {
      val projection =
        arrayOf(
          MediaStore.Audio.Media._ID,
          MediaStore.Audio.Media.TITLE,
          MediaStore.Audio.Media.ARTIST,
          MediaStore.Audio.Media.DISPLAY_NAME,
          MediaStore.Audio.Media.MIME_TYPE,
          MediaStore.Audio.Media.SIZE,
          MediaStore.Audio.Media.DURATION,
          MediaStore.Audio.Media.DATE_ADDED,
        )
      resolver
        .query(
          MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
          projection,
          null,
          null,
          "${MediaStore.Audio.Media.DATE_ADDED} DESC",
        )
        ?.use { cursor ->
          val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
          val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
          val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
          val nameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
          val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
          val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
          val durCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
          var count = 0
          while (cursor.moveToNext() && count < limit) {
            val id = cursor.getLong(idCol)
            val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
            val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else "audio_$id.mp3"
            val title =
              (if (titleCol >= 0) cursor.getString(titleCol).orEmpty() else "").ifBlank {
                name.substringBeforeLast('.')
              }
            val artistRaw = if (artistCol >= 0) cursor.getString(artistCol).orEmpty() else ""
            val artist =
              if (artistRaw.isBlank() || artistRaw == "<unknown>") "ناشناس" else artistRaw
            val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else "audio/mpeg"
            val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
            val dur = if (durCol >= 0) cursor.getLong(durCol) else 0L
            if (size > 0L) {
              items.add(
                DeviceAudioItem(
                  id = id,
                  uri = uri,
                  title = title,
                  artist = artist,
                  displayName = name.ifBlank { "$title.mp3" },
                  mimeType = mime.ifBlank { "audio/mpeg" },
                  sizeBytes = size,
                  durationMs = dur.coerceAtLeast(0L),
                )
              )
              count++
            }
          }
        }
    }
    items
  }
}
