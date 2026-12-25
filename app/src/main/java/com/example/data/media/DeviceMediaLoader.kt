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
  val mediaStoreId: Long = if (id >= 0L) id else -id - 1L,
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

  private fun computeEffectiveTimestampSec(
    dateAddedRaw: Long,
    dateModifiedRaw: Long,
    dateTakenRaw: Long,
    nowSec: Long,
  ): Long {
    val maxValidSec = nowSec + 3_600L // allow up to +1h clock skew; reject corrupt future dates
    fun cleanSec(raw: Long): Long {
      if (raw <= 0L) return 0L
      val sec = if (raw > 100_000_000_000L) raw / 1000L else raw
      return if (sec in 1L..maxValidSec) sec else 0L
    }
    val added = cleanSec(dateAddedRaw)
    val modified = cleanSec(dateModifiedRaw)
    val taken = cleanSec(if (dateTakenRaw > 100_000_000_000L) dateTakenRaw / 1000L else dateTakenRaw)
    val primary = maxOf(added, modified)
    return if (primary > 0L) primary else taken
  }

  suspend fun loadVisualMediaPage(
    context: Context,
    pageSize: Int = 90,
    imageOffset: Int = 0,
    videoOffset: Int = 0,
  ): VisualMediaPage = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val nowSec = System.currentTimeMillis() / 1000L
    val upperDateBoundSec = nowSec + 86_400L
    val fetchPerType = pageSize + 1
    val idProbeLimit = maxOf(120, pageSize)

    val baseSelection =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        "${MediaStore.MediaColumns.SIZE} > 0 AND ${MediaStore.MediaColumns.IS_PENDING} = 0"
      } else {
        "${MediaStore.MediaColumns.SIZE} > 0"
      }

    fun queryCursor(
      collection: Uri,
      projection: Array<String>,
      selection: String,
      selectionArgs: Array<String>?,
      sortColumns: Array<String>,
      offset: Int,
      limit: Int,
    ): Cursor? {
      return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val args =
          Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
            if (selectionArgs != null) {
              putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selectionArgs)
            }
            putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
            putInt(ContentResolver.QUERY_ARG_OFFSET, offset)
            putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS, sortColumns)
            putInt(
              ContentResolver.QUERY_ARG_SORT_DIRECTION,
              ContentResolver.QUERY_SORT_DIRECTION_DESCENDING,
            )
          }
        resolver.query(collection, projection, args, null)
      } else {
        val sortOrder = sortColumns.joinToString(", ") { "$it DESC" }
        resolver.query(collection, projection, selection, selectionArgs, sortOrder)
      }
    }

    fun readMediaRows(
      collection: Uri,
      projection: Array<String>,
      isVideo: Boolean,
      selection: String,
      selectionArgs: Array<String>?,
      sortColumns: Array<String>,
      offset: Int,
      limit: Int,
    ): Pair<List<DeviceVisualMediaItem>, Boolean> {
      val list = ArrayList<DeviceVisualMediaItem>(limit.coerceAtMost(200))
      var hasMoreRows = false
      runCatching {
        queryCursor(
          collection = collection,
          projection = projection,
          selection = selection,
          selectionArgs = selectionArgs,
          sortColumns = sortColumns,
          offset = offset,
          limit = limit + 1,
        )?.use { cursor ->
          val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
          val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
          val mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
          val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
          val dateAddedCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
          val dateModCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
          val dateTakenCol =
            if (isVideo) cursor.getColumnIndex(MediaStore.Video.Media.DATE_TAKEN)
            else cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
          val durCol = if (isVideo) cursor.getColumnIndex(MediaStore.Video.Media.DURATION) else -1
          val pendingCol =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
              cursor.getColumnIndex(MediaStore.MediaColumns.IS_PENDING)
            } else -1

          val canStart =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R || offset <= 0) {
              true
            } else {
              cursor.moveToPosition(offset - 1)
            }
          if (canStart) {
            while (cursor.moveToNext()) {
              if (list.size >= limit) {
                hasMoreRows = true
                break
              }
              val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
              val isPending = pendingCol >= 0 && cursor.getInt(pendingCol) == 1
              if (size <= 0L || isPending) continue
              val rawId = cursor.getLong(idCol)
              val uri = ContentUris.withAppendedId(collection, rawId)
              val fallbackName = if (isVideo) "video_$rawId.mp4" else "image_$rawId.jpg"
              val fallbackMime = if (isVideo) "video/mp4" else "image/jpeg"
              val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else fallbackName
              val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else fallbackMime
              val dateAdded = if (dateAddedCol >= 0) cursor.getLong(dateAddedCol) else 0L
              val dateMod = if (dateModCol >= 0) cursor.getLong(dateModCol) else 0L
              val dateTaken = if (dateTakenCol >= 0) cursor.getLong(dateTakenCol) else 0L
              val effDateSec =
                computeEffectiveTimestampSec(
                  dateAddedRaw = dateAdded,
                  dateModifiedRaw = dateMod,
                  dateTakenRaw = dateTaken,
                  nowSec = nowSec,
                )
              val duration =
                if (durCol >= 0) cursor.getLong(durCol).coerceAtLeast(0L) else 0L
              list.add(
                DeviceVisualMediaItem(
                  id = if (isVideo) -rawId - 1L else rawId,
                  uri = uri,
                  displayName = name.ifBlank { fallbackName },
                  mimeType = mime.ifBlank { fallbackMime },
                  sizeBytes = size,
                  dateAddedSec = effDateSec,
                  isVideo = isVideo,
                  durationMs = duration,
                  mediaStoreId = rawId,
                )
              )
            }
          }
        }
      }
      return list to hasMoreRows
    }

    val imageProjection =
      buildList {
        add(MediaStore.Images.Media._ID)
        add(MediaStore.Images.Media.DISPLAY_NAME)
        add(MediaStore.Images.Media.MIME_TYPE)
        add(MediaStore.Images.Media.SIZE)
        add(MediaStore.Images.Media.DATE_ADDED)
        add(MediaStore.Images.Media.DATE_MODIFIED)
        add(MediaStore.Images.Media.DATE_TAKEN)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          add(MediaStore.Images.Media.IS_PENDING)
        }
      }.toTypedArray()

    val videoProjection =
      buildList {
        add(MediaStore.Video.Media._ID)
        add(MediaStore.Video.Media.DISPLAY_NAME)
        add(MediaStore.Video.Media.MIME_TYPE)
        add(MediaStore.Video.Media.SIZE)
        add(MediaStore.Video.Media.DATE_ADDED)
        add(MediaStore.Video.Media.DATE_MODIFIED)
        add(MediaStore.Video.Media.DATE_TAKEN)
        add(MediaStore.Video.Media.DURATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          add(MediaStore.Video.Media.IS_PENDING)
        }
      }.toTypedArray()

    val sortByNewest = compareByDescending<DeviceVisualMediaItem> { it.dateAddedSec }
      .thenByDescending { it.mediaStoreId }

    val isFirstPage = imageOffset == 0 && videoOffset == 0
    if (isFirstPage) {
      val imageMap = LinkedHashMap<Long, DeviceVisualMediaItem>(idProbeLimit + fetchPerType)
      val videoMap = LinkedHashMap<Long, DeviceVisualMediaItem>(idProbeLimit + fetchPerType)
      val validModSelection = "$baseSelection AND ${MediaStore.MediaColumns.DATE_MODIFIED} <= ?"
      val validAddSelection = "$baseSelection AND ${MediaStore.MediaColumns.DATE_ADDED} <= ?"
      val boundArgs = arrayOf(upperDateBoundSec.toString())

      // 1) Highest _ID (auto-incrementing: guarantees fresh screenshots/camera photos even with corrupt dates)
      val (imgById, moreImgId) =
        readMediaRows(
          collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
          projection = imageProjection,
          isVideo = false,
          selection = baseSelection,
          selectionArgs = null,
          sortColumns = arrayOf(MediaStore.MediaColumns._ID),
          offset = 0,
          limit = idProbeLimit,
        )
      imgById.forEach { imageMap[it.id] = it }

      // 2) Valid DATE_MODIFIED DESC
      val (imgByMod, moreImgMod) =
        readMediaRows(
          collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
          projection = imageProjection,
          isVideo = false,
          selection = validModSelection,
          selectionArgs = boundArgs,
          sortColumns = arrayOf(MediaStore.MediaColumns.DATE_MODIFIED, MediaStore.MediaColumns._ID),
          offset = 0,
          limit = fetchPerType,
        )
      imgByMod.forEach { imageMap.putIfAbsent(it.id, it) }

      // 3) Valid DATE_ADDED DESC
      val (imgByAdd, moreImgAdd) =
        readMediaRows(
          collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
          projection = imageProjection,
          isVideo = false,
          selection = validAddSelection,
          selectionArgs = boundArgs,
          sortColumns = arrayOf(MediaStore.MediaColumns.DATE_ADDED, MediaStore.MediaColumns._ID),
          offset = 0,
          limit = fetchPerType,
        )
      imgByAdd.forEach { imageMap.putIfAbsent(it.id, it) }

      // Videos: same 3-query union
      val (vidById, moreVidId) =
        readMediaRows(
          collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
          projection = videoProjection,
          isVideo = true,
          selection = baseSelection,
          selectionArgs = null,
          sortColumns = arrayOf(MediaStore.MediaColumns._ID),
          offset = 0,
          limit = idProbeLimit,
        )
      vidById.forEach { videoMap[it.id] = it }

      val (vidByMod, moreVidMod) =
        readMediaRows(
          collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
          projection = videoProjection,
          isVideo = true,
          selection = validModSelection,
          selectionArgs = boundArgs,
          sortColumns = arrayOf(MediaStore.MediaColumns.DATE_MODIFIED, MediaStore.MediaColumns._ID),
          offset = 0,
          limit = fetchPerType,
        )
      vidByMod.forEach { videoMap.putIfAbsent(it.id, it) }

      val (vidByAdd, moreVidAdd) =
        readMediaRows(
          collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
          projection = videoProjection,
          isVideo = true,
          selection = validAddSelection,
          selectionArgs = boundArgs,
          sortColumns = arrayOf(MediaStore.MediaColumns.DATE_ADDED, MediaStore.MediaColumns._ID),
          offset = 0,
          limit = fetchPerType,
        )
      vidByAdd.forEach { videoMap.putIfAbsent(it.id, it) }

      // Fallback if union is smaller than pageSize (e.g., unusual clock devices)
      if (imageMap.size + videoMap.size < pageSize) {
        val (imgFallback, _) =
          readMediaRows(
            collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection = imageProjection,
            isVideo = false,
            selection = baseSelection,
            selectionArgs = null,
            sortColumns = arrayOf(MediaStore.MediaColumns._ID),
            offset = 0,
            limit = pageSize,
          )
        imgFallback.forEach { imageMap.putIfAbsent(it.id, it) }
        val (vidFallback, _) =
          readMediaRows(
            collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            projection = videoProjection,
            isVideo = true,
            selection = baseSelection,
            selectionArgs = null,
            sortColumns = arrayOf(MediaStore.MediaColumns._ID),
            offset = 0,
            limit = pageSize,
          )
        vidFallback.forEach { videoMap.putIfAbsent(it.id, it) }
      }

      val combined = ArrayList<DeviceVisualMediaItem>(imageMap.size + videoMap.size)
      combined.addAll(imageMap.values)
      combined.addAll(videoMap.values)
      combined.sortWith(sortByNewest)

      val emitted = combined.take(pageSize)
      val emittedImages = emitted.count { !it.isVideo }
      val emittedVideos = emitted.count { it.isVideo }
      val hasMore =
        combined.size > pageSize ||
          moreImgId ||
          moreImgMod ||
          moreImgAdd ||
          moreVidId ||
          moreVidMod ||
          moreVidAdd

      VisualMediaPage(
        items = emitted,
        nextImageOffset = emittedImages,
        nextVideoOffset = emittedVideos,
        hasMore = hasMore,
      )
    } else {
      val (images, moreImages) =
        readMediaRows(
          collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
          projection = imageProjection,
          isVideo = false,
          selection = baseSelection,
          selectionArgs = null,
          sortColumns =
            arrayOf(
              MediaStore.MediaColumns.DATE_MODIFIED,
              MediaStore.MediaColumns.DATE_ADDED,
              MediaStore.MediaColumns._ID,
            ),
          offset = imageOffset,
          limit = fetchPerType,
        )
      val (videos, moreVideos) =
        readMediaRows(
          collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
          projection = videoProjection,
          isVideo = true,
          selection = baseSelection,
          selectionArgs = null,
          sortColumns =
            arrayOf(
              MediaStore.MediaColumns.DATE_MODIFIED,
              MediaStore.MediaColumns.DATE_ADDED,
              MediaStore.MediaColumns._ID,
            ),
          offset = videoOffset,
          limit = fetchPerType,
        )

      val sortedImages = images.sortedWith(sortByNewest)
      val sortedVideos = videos.sortedWith(sortByNewest)
      val merged = ArrayList<DeviceVisualMediaItem>(pageSize)
      var imgIdx = 0
      var vidIdx = 0
      while (merged.size < pageSize && (imgIdx < sortedImages.size || vidIdx < sortedVideos.size)) {
        val takeImage =
          when {
            imgIdx >= sortedImages.size -> false
            vidIdx >= sortedVideos.size -> true
            else -> sortByNewest.compare(sortedImages[imgIdx], sortedVideos[vidIdx]) <= 0
          }
        if (takeImage) {
          merged.add(sortedImages[imgIdx++])
        } else {
          merged.add(sortedVideos[vidIdx++])
        }
      }

      val hasMore = imgIdx < sortedImages.size || vidIdx < sortedVideos.size || moreImages || moreVideos
      VisualMediaPage(
        items = merged,
        nextImageOffset = imageOffset + imgIdx,
        nextVideoOffset = videoOffset + vidIdx,
        hasMore = hasMore,
      )
    }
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
