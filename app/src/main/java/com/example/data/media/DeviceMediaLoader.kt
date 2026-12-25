package com.example.data.media

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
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

    fun normalizeEpochSec(raw: Long): Long = if (raw > 100_000_000_000L) raw / 1000L else raw

    fun queryMediaPageCursor(
      collection: Uri,
      projection: Array<String>,
      offset: Int,
      limit: Int,
      dateColName: String,
      idColName: String,
    ): Cursor? {
      return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val args =
          Bundle().apply {
            putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
            putInt(ContentResolver.QUERY_ARG_OFFSET, offset)
            putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS, arrayOf(dateColName, idColName))
            putInt(
              ContentResolver.QUERY_ARG_SORT_DIRECTION,
              ContentResolver.QUERY_SORT_DIRECTION_DESCENDING,
            )
          }
        resolver.query(collection, projection, args, null)
      } else {
        resolver.query(
          collection,
          projection,
          null,
          null,
          "$dateColName DESC, $idColName DESC",
        )
      }
    }

    runCatching {
      val imageProjection =
        buildList {
          add(MediaStore.Images.Media._ID)
          add(MediaStore.Images.Media.DISPLAY_NAME)
          add(MediaStore.Images.Media.MIME_TYPE)
          add(MediaStore.Images.Media.SIZE)
          add(MediaStore.Images.Media.DATE_ADDED)
          add(MediaStore.Images.Media.DATE_MODIFIED)
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            add(MediaStore.Images.Media.IS_PENDING)
          }
        }.toTypedArray()
      queryMediaPageCursor(
        collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
        projection = imageProjection,
        offset = imageOffset,
        limit = fetchPerType,
        dateColName = MediaStore.Images.Media.DATE_ADDED,
        idColName = MediaStore.Images.Media._ID,
      )?.use { cursor ->
          val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
          val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
          val mimeCol = cursor.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)
          val sizeCol = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
          val dateCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
          val modCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
          val pendingCol =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
              cursor.getColumnIndex(MediaStore.Images.Media.IS_PENDING)
            } else -1
          val canStart =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R || imageOffset <= 0) {
              true
            } else {
              cursor.moveToPosition(imageOffset - 1)
            }
          if (canStart) {
            var count = 0
            while (cursor.moveToNext()) {
              if (count >= pageSize) {
                moreImagesInStore = true
                break
              }
              val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
              val isPending = pendingCol >= 0 && cursor.getInt(pendingCol) == 1
              if (size <= 0L || isPending) {
                count++
                continue
              }
              val id = cursor.getLong(idCol)
              val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
              val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else "image_$id.jpg"
              val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else "image/jpeg"
              val dateAdded = if (dateCol >= 0) cursor.getLong(dateCol) else 0L
              val dateMod = if (modCol >= 0) cursor.getLong(modCol) else 0L
              val effDateSec = normalizeEpochSec(if (dateAdded > 0L) dateAdded else dateMod)
              images.add(
                DeviceVisualMediaItem(
                  id = id,
                  uri = uri,
                  displayName = name.ifBlank { "image_$id.jpg" },
                  mimeType = mime.ifBlank { "image/jpeg" },
                  sizeBytes = size,
                  dateAddedSec = effDateSec,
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
        buildList {
          add(MediaStore.Video.Media._ID)
          add(MediaStore.Video.Media.DISPLAY_NAME)
          add(MediaStore.Video.Media.MIME_TYPE)
          add(MediaStore.Video.Media.SIZE)
          add(MediaStore.Video.Media.DATE_ADDED)
          add(MediaStore.Video.Media.DATE_MODIFIED)
          add(MediaStore.Video.Media.DURATION)
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            add(MediaStore.Video.Media.IS_PENDING)
          }
        }.toTypedArray()
      queryMediaPageCursor(
        collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
        projection = videoProjection,
        offset = videoOffset,
        limit = fetchPerType,
        dateColName = MediaStore.Video.Media.DATE_ADDED,
        idColName = MediaStore.Video.Media._ID,
      )?.use { cursor ->
          val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
          val nameCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
          val mimeCol = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
          val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
          val dateCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
          val modCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
          val durCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
          val pendingCol =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
              cursor.getColumnIndex(MediaStore.Video.Media.IS_PENDING)
            } else -1
          val canStart =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R || videoOffset <= 0) {
              true
            } else {
              cursor.moveToPosition(videoOffset - 1)
            }
          if (canStart) {
            var count = 0
            while (cursor.moveToNext()) {
              if (count >= pageSize) {
                moreVideosInStore = true
                break
              }
              val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
              val isPending = pendingCol >= 0 && cursor.getInt(pendingCol) == 1
              if (size <= 0L || isPending) {
                count++
                continue
              }
              val id = cursor.getLong(idCol)
              val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
              val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else "video_$id.mp4"
              val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else "video/mp4"
              val dateAdded = if (dateCol >= 0) cursor.getLong(dateCol) else 0L
              val dateMod = if (modCol >= 0) cursor.getLong(modCol) else 0L
              val effDateSec = normalizeEpochSec(if (dateAdded > 0L) dateAdded else dateMod)
              val duration = if (durCol >= 0) cursor.getLong(durCol) else 0L
              videos.add(
                DeviceVisualMediaItem(
                  id = -id - 1L, // Avoid key collision with image IDs
                  uri = uri,
                  displayName = name.ifBlank { "video_$id.mp4" },
                  mimeType = mime.ifBlank { "video/mp4" },
                  sizeBytes = size,
                  dateAddedSec = effDateSec,
                  isVideo = true,
                  durationMs = duration.coerceAtLeast(0L),
                )
              )
              count++
            }
          }
        }
    }

    // Ensure both lists are sorted descending on normalized epoch seconds before interleaving
    images.sortByDescending { it.dateAddedSec }
    videos.sortByDescending { it.dateAddedSec }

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
