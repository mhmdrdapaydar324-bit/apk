package com.example.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.util.Base64
import android.util.Log
import android.util.LruCache
import android.view.Surface
import android.view.TextureView
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.annotation.OptIn as Media3OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.Coil
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.memory.MemoryCache
import coil.request.ImageRequest
import coil.request.repeatCount
import coil.request.videoFrameMillis
import coil.size.Precision
import com.example.CardinalApplication
import com.example.data.local.DownloadPreferences
import com.example.data.media.BlurredThumbBitmapCache
import com.example.data.media.CardinalDownloadManager
import com.example.data.media.CardinalVideoCache
import com.example.data.media.DownloadCategory
import com.example.data.media.DownloadState
import com.example.data.media.MediaAspectRatioCache
import com.example.data.media.MediaBoxSize
import com.example.data.media.MediaThumbnailGenerator
import com.example.data.media.RemoteMicroThumbFetcher
import com.example.data.media.computeTelegramMediaBoxSize
import com.example.data.media.DownloadedFileRecord
import com.example.data.media.GifItem
import com.example.data.media.GifStreamCache
import com.example.data.media.HtmlVideoUrlResolver
import com.example.data.model.MediaDto
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.example.ui.theme.*
import com.example.util.AdTargetParser
import com.example.util.Formatters
import com.example.util.NetworkPolicyHelper
import com.example.util.rememberCardinalNetworkType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

enum class CardinalBadgeKind { BLUE, YELLOW, RED }

private val combinedBadgeBitmapCache = LruCache<Long, ImageBitmap>(32)

private fun renderCombinedBadgeBitmap(
  mask: Int,
  px: Int,
  gapPx: Int,
): ImageBitmap {
  val key = (mask.toLong() shl 40) or (px.toLong() shl 16) or gapPx.toLong()
  combinedBadgeBitmapCache.get(key)?.let { return it }
  val count = Integer.bitCount(mask).coerceAtLeast(1)
  val totalW = (count * px + (count - 1) * gapPx).coerceAtLeast(1)
  val safeH = px.coerceAtLeast(1)
  val bitmap = ImageBitmap(totalW, safeH)
  val canvas = Canvas(bitmap)
  val drawScope = CanvasDrawScope()
  drawScope.draw(
    density = androidx.compose.ui.unit.Density(1f),
    layoutDirection = LayoutDirection.Ltr,
    canvas = canvas,
    size = Size(totalW.toFloat(), safeH.toFloat()),
  ) {
    var x = 0
    if ((mask and 1) != 0) {
      drawImage(renderVerifiedBadgeBitmap(safeH, CardinalBadgeKind.BLUE), dstOffset = IntOffset(x, 0))
      x += safeH + gapPx
    }
    if ((mask and 2) != 0) {
      drawImage(renderVerifiedBadgeBitmap(safeH, CardinalBadgeKind.YELLOW), dstOffset = IntOffset(x, 0))
      x += safeH + gapPx
    }
    if ((mask and 4) != 0) {
      drawImage(renderVerifiedBadgeBitmap(safeH, CardinalBadgeKind.RED), dstOffset = IntOffset(x, 0))
    }
  }
  combinedBadgeBitmapCache.put(key, bitmap)
  return bitmap
}

/**
 * Displays Blue Official Verification Badge, Yellow Premium Checkmark Badge, and/or Red Badge
 * as a single cached bitmap Image to avoid multi-node Row overhead in fast-scrolling lists.
 */
@Composable
fun VerifiedBadgesRow(
  isVerifiedBlue: Boolean,
  isPremiumYellow: Boolean,
  modifier: Modifier = Modifier,
  badgeSize: Dp = 16.dp,
  isPremiumRed: Boolean = false,
) {
  val mask =
    (if (isVerifiedBlue) 1 else 0) or
      (if (isPremiumYellow) 2 else 0) or
      (if (isPremiumRed) 4 else 0)
  if (mask == 0) return
  val density = LocalDensity.current
  val px = with(density) { badgeSize.roundToPx().coerceAtLeast(1) }
  if (Integer.bitCount(mask) == 1) {
    val kind =
      when (mask) {
        1 -> CardinalBadgeKind.BLUE
        2 -> CardinalBadgeKind.YELLOW
        else -> CardinalBadgeKind.RED
      }
    val bitmap = remember(px, kind) { renderVerifiedBadgeBitmap(px, kind) }
    Image(
      bitmap = bitmap,
      contentDescription = null,
      modifier = modifier.size(badgeSize),
    )
    return
  }
  val gapPx = with(density) { 3.dp.roundToPx().coerceAtLeast(1) }
  val count = Integer.bitCount(mask)
  val totalWidth = badgeSize * count + 3.dp * (count - 1)
  val combined = remember(mask, px, gapPx) { renderCombinedBadgeBitmap(mask, px, gapPx) }
  Image(
    bitmap = combined,
    contentDescription = null,
    modifier = modifier.size(width = totalWidth, height = badgeSize),
  )
}

private val verifiedBadgeBitmapCache = LruCache<Long, ImageBitmap>(24)

private fun renderVerifiedBadgeBitmap(px: Int, kind: CardinalBadgeKind): ImageBitmap {
  val key = (kind.ordinal.toLong() shl 32) or px.toLong()
  verifiedBadgeBitmapCache.get(key)?.let { return it }
  val safePx = px.coerceAtLeast(1)
  val bitmap = ImageBitmap(safePx, safePx)
  val canvas = Canvas(bitmap)
  val drawScope = CanvasDrawScope()
  val drawSize = Size(safePx.toFloat(), safePx.toFloat())
  val cx = drawSize.width / 2f
  val cy = drawSize.height / 2f
  val outerR = drawSize.minDimension / 2f
  val innerR = outerR * 0.78f
  val points = 16
  val path = Path()
  for (i in 0 until points) {
    val angle = (i * 2.0 * PI / points) - PI / 2.0
    val r = if (i % 2 == 0) outerR else innerR
    val x = cx + (r * cos(angle)).toFloat()
    val y = cy + (r * sin(angle)).toFloat()
    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
  }
  path.close()
  val checkPath =
    Path().apply {
      moveTo(cx - outerR * 0.36f, cy + outerR * 0.02f)
      lineTo(cx - outerR * 0.08f, cy + outerR * 0.30f)
      lineTo(cx + outerR * 0.38f, cy - outerR * 0.24f)
    }
  val checkStroke = Stroke(width = outerR * 0.22f, cap = StrokeCap.Round)
  drawScope.draw(
    density = androidx.compose.ui.unit.Density(1f),
    layoutDirection = LayoutDirection.Ltr,
    canvas = canvas,
    size = drawSize,
  ) {
    when (kind) {
      CardinalBadgeKind.BLUE -> drawPath(path = path, color = VerifiedBlue)
      CardinalBadgeKind.YELLOW -> {
        val goldBrush =
          Brush.linearGradient(
            colors = listOf(PremiumGoldStart, PremiumGoldEnd),
            start = Offset.Zero,
            end = Offset(drawSize.width, drawSize.height),
          )
        drawPath(path = path, brush = goldBrush)
      }
      CardinalBadgeKind.RED -> {
        val redBrush =
          Brush.linearGradient(
            colors = listOf(PremiumRedStart, PremiumRedMid, PremiumRedEnd),
            start = Offset.Zero,
            end = Offset(drawSize.width, drawSize.height),
          )
        drawPath(path = path, brush = redBrush)
      }
    }
    drawPath(path = checkPath, color = Color.White, style = checkStroke)
  }
  verifiedBadgeBitmapCache.put(key, bitmap)
  return bitmap
}

@Composable
fun OfficialBlueBadge(size: Dp = 16.dp) {
  val px = with(LocalDensity.current) { size.roundToPx().coerceAtLeast(1) }
  val bitmap = remember(px) { renderVerifiedBadgeBitmap(px, CardinalBadgeKind.BLUE) }
  Image(
    bitmap = bitmap,
    contentDescription = null,
    modifier = Modifier.size(size),
  )
}

@Composable
fun PremiumYellowBadge(size: Dp = 16.dp) {
  val px = with(LocalDensity.current) { size.roundToPx().coerceAtLeast(1) }
  val bitmap = remember(px) { renderVerifiedBadgeBitmap(px, CardinalBadgeKind.YELLOW) }
  Image(
    bitmap = bitmap,
    contentDescription = null,
    modifier = Modifier.size(size),
  )
}

@Composable
fun PremiumRedBadge(size: Dp = 16.dp) {
  val px = with(LocalDensity.current) { size.roundToPx().coerceAtLeast(1) }
  val bitmap = remember(px) { renderVerifiedBadgeBitmap(px, CardinalBadgeKind.RED) }
  Image(
    bitmap = bitmap,
    contentDescription = null,
    modifier = Modifier.size(size),
  )
}

val LocalIsChatScrolling = staticCompositionLocalOf<() -> Boolean> { { false } }

object ActiveInlineGifController {
  private val _activeUrl = MutableStateFlow<String?>(null)
  val activeUrl: StateFlow<String?> = _activeUrl.asStateFlow()

  fun activate(url: String) {
    _activeUrl.value = url
  }

  fun deactivate(url: String) {
    if (_activeUrl.value == url) _activeUrl.value = null
  }
}

private object GifVideoPlayerCoordinator {
  private val maxActive: Int
    get() = if (CardinalApplication.effectiveLowRam) 1 else 3
  private val activePlayers = LinkedHashMap<Any, () -> Unit>(8, 0.75f, true)

  @Synchronized
  fun register(key: Any, stopAction: () -> Unit) {
    activePlayers[key] = stopAction
    val limit = maxActive
    while (activePlayers.size > limit) {
      val it = activePlayers.entries.iterator()
      if (it.hasNext()) {
        val oldest = it.next()
        it.remove()
        runCatching { oldest.value() }
      } else {
        break
      }
    }
  }

  @Synchronized
  fun unregister(key: Any) {
    activePlayers.remove(key)
  }
}

private val avatarRingBitmapCache = LruCache<Long, ImageBitmap>(32)

fun clearAvatarRingBitmapCache() {
  avatarRingBitmapCache.evictAll()
}

private fun renderAvatarRingBitmap(
  sizePx: Int,
  strokePx: Float,
  style: AvatarRingStyle,
): ImageBitmap {
  val key = (style.ordinal.toLong() shl 40) or (sizePx.toLong() shl 16) or strokePx.toInt().toLong()
  avatarRingBitmapCache.get(key)?.let { return it }
  val safePx = sizePx.coerceAtLeast(4)
  val bitmap = ImageBitmap(safePx, safePx)
  val canvas = Canvas(bitmap)
  val drawScope = CanvasDrawScope()
  val drawSize = Size(safePx.toFloat(), safePx.toFloat())
  val brush =
    when (style) {
      AvatarRingStyle.GOLD -> RING_GOLD_BRUSH
      AvatarRingStyle.BLUE -> RING_BLUE_BRUSH
      AvatarRingStyle.DUAL -> RING_DUAL_BRUSH
      AvatarRingStyle.NONE -> SolidColor(Color.Transparent)
    }
  val inset = strokePx / 2f
  drawScope.draw(
    density = androidx.compose.ui.unit.Density(1f),
    layoutDirection = LayoutDirection.Ltr,
    canvas = canvas,
    size = drawSize,
  ) {
    drawCircle(
      brush = brush,
      radius = (drawSize.minDimension - strokePx) / 2f,
      center = Offset(drawSize.width / 2f, drawSize.height / 2f),
      style = Stroke(width = strokePx),
    )
    if (inset < 0f) return@draw
  }
  avatarRingBitmapCache.put(key, bitmap)
  return bitmap
}

private fun avatarDataUriCacheMaxKb(): Int =
  when {
    CardinalApplication.effectiveUltraLowEnd -> 1024
    CardinalApplication.effectiveLowRam -> 1536
    else -> 3 * 1024
  }

private fun mediaDataUriCacheMaxKb(): Int =
  when {
    CardinalApplication.effectiveUltraLowEnd -> 1536
    CardinalApplication.effectiveLowRam -> 2560
    else -> 5 * 1024
  }

private val avatarDataUriBitmapCache =
  object : LruCache<String, ImageBitmap>(avatarDataUriCacheMaxKb()) {
    override fun sizeOf(key: String, value: ImageBitmap): Int {
      val bpp =
        if (value.config == androidx.compose.ui.graphics.ImageBitmapConfig.Rgb565) 2L else 4L
      val kb = ((value.width.toLong() * value.height.toLong() * bpp) / 1024L).toInt()
      return kb.coerceAtLeast(1)
    }
  }

private val mediaDataUriBitmapCache =
  object : LruCache<String, ImageBitmap>(mediaDataUriCacheMaxKb()) {
    override fun sizeOf(key: String, value: ImageBitmap): Int {
      val bpp =
        if (value.config == androidx.compose.ui.graphics.ImageBitmapConfig.Rgb565) 2L else 4L
      val kb = ((value.width.toLong() * value.height.toLong() * bpp) / 1024L).toInt()
      return kb.coerceAtLeast(1)
    }
  }

private val avatarBrushCache = LruCache<Long, Brush>(64)

private fun dataUriCacheFor(maxDim: Int): LruCache<String, ImageBitmap> =
  if (maxDim <= 160) avatarDataUriBitmapCache else mediaDataUriBitmapCache

private fun dataUriCacheKey(url: String, maxDim: Int): String =
  if (maxDim == 128 || maxDim == 512) url else "$maxDim:$url"

fun syncDataUriBitmapCacheLimits() {
  avatarDataUriBitmapCache.resize(avatarDataUriCacheMaxKb())
  mediaDataUriBitmapCache.resize(mediaDataUriCacheMaxKb())
}

fun clearDataUriBitmapCache() {
  avatarDataUriBitmapCache.evictAll()
  mediaDataUriBitmapCache.evictAll()
}

fun trimDataUriBitmapCache(aggressive: Boolean) {
  syncDataUriBitmapCacheLimits()
  if (aggressive) {
    mediaDataUriBitmapCache.evictAll()
    avatarDataUriBitmapCache.trimToSize(if (CardinalApplication.effectiveUltraLowEnd) 512 else 1024)
  } else {
    mediaDataUriBitmapCache.trimToSize((mediaDataUriCacheMaxKb() / 2).coerceAtLeast(512))
    avatarDataUriBitmapCache.trimToSize((avatarDataUriCacheMaxKb() / 2).coerceAtLeast(512))
  }
}

fun decodeDataUriImageBitmap(
  url: String?,
  maxDim: Int = 512,
  useCache: Boolean = true,
): ImageBitmap? {
  if (url == null || !url.startsWith("data:image/", ignoreCase = true)) return null
  val cache = if (useCache) dataUriCacheFor(maxDim) else null
  val cacheKey = if (useCache) dataUriCacheKey(url, maxDim) else ""
  cache?.get(cacheKey)?.let { return it }
  val decoded =
    try {
      val commaIdx = url.indexOf(',')
      if (commaIdx <= 0) return null
      val bytes = Base64.decode(url.substring(commaIdx + 1), Base64.DEFAULT)
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
      var sampleSize = 1
      val safeMax = maxDim.coerceAtLeast(64)
      while (bounds.outWidth / (sampleSize * 2) >= safeMax && bounds.outHeight / (sampleSize * 2) >= safeMax) {
        sampleSize *= 2
      }
      val isOpaqueJpeg =
        url.startsWith("data:image/jpeg", ignoreCase = true) ||
          url.startsWith("data:image/jpg", ignoreCase = true)
      val opts =
        BitmapFactory.Options().apply {
          inSampleSize = sampleSize
          inPreferredConfig =
            if (isOpaqueJpeg && CardinalApplication.effectiveLowRam) Bitmap.Config.RGB_565
            else Bitmap.Config.ARGB_8888
        }
      val rawBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
      val largest = maxOf(rawBitmap.width, rawBitmap.height)
      val finalBitmap =
        if (largest > safeMax) {
          val scale = safeMax.toFloat() / largest.toFloat()
          val tw = (rawBitmap.width * scale).toInt().coerceAtLeast(1)
          val th = (rawBitmap.height * scale).toInt().coerceAtLeast(1)
          val scaled = android.graphics.Bitmap.createScaledBitmap(rawBitmap, tw, th, true)
          if (scaled !== rawBitmap) rawBitmap.recycle()
          scaled
        } else {
          rawBitmap
        }
      finalBitmap.asImageBitmap()
    } catch (_: Throwable) {
      null
    }
  if (decoded != null && cache != null) {
    cache.put(cacheKey, decoded)
  }
  return decoded
}

@Composable
fun rememberDataUriImageBitmap(
  url: String?,
  maxDim: Int = 512,
  useCache: Boolean = true,
): ImageBitmap? {
  if (url.isNullOrBlank() || !url.startsWith("data:image/", ignoreCase = true)) return null
  val cached =
    if (useCache) {
      remember(url, maxDim) { dataUriCacheFor(maxDim).get(dataUriCacheKey(url, maxDim)) }
    } else {
      null
    }
  if (cached != null) return cached
  val state = produceState<ImageBitmap?>(initialValue = null, key1 = url, key2 = maxDim, key3 = useCache) {
    value = withContext(Dispatchers.Default) { decodeDataUriImageBitmap(url, maxDim = maxDim, useCache = useCache) }
  }
  return state.value
}

enum class AvatarRingStyle { NONE, BLUE, GOLD, DUAL }

fun resolveAvatarRingStyle(
  isVerifiedBlue: Boolean = false,
  isPremiumYellow: Boolean = false,
  isSavedMessages: Boolean = false,
  isSupportBot: Boolean = false,
): AvatarRingStyle = when {
  (isVerifiedBlue || isSavedMessages || isSupportBot) && isPremiumYellow -> AvatarRingStyle.DUAL
  isVerifiedBlue || isSavedMessages || isSupportBot -> AvatarRingStyle.BLUE
  isPremiumYellow -> AvatarRingStyle.GOLD
  else -> AvatarRingStyle.NONE
}

@Composable
fun OfficialBotBadge(modifier: Modifier = Modifier) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(6.dp),
    color = Color(0x2E0EA5E9),
    border = BorderStroke(0.75.dp, Color(0x6138BDF8)),
  ) {
    Text(
      text = "ربات رسمی",
      color = Color(0xFF38BDF8),
      fontSize = 9.5.sp,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
      modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp),
    )
  }
}

@Composable
fun VipChip(modifier: Modifier = Modifier) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(6.dp),
    color = Color(0x29F5C451),
    border = BorderStroke(0.75.dp, Color(0x70F5C451)),
  ) {
    Text(
      text = "VIP",
      color = Color(0xFFF5C451),
      fontSize = 9.5.sp,
      fontWeight = FontWeight.Bold,
      maxLines = 1,
      modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
    )
  }
}

private val SAVED_AVATAR_BRUSH = Brush.linearGradient(listOf(Color(0xFF4BA3E3), Color(0xFF2AABEE)))
private val SUPPORT_BOT_BRUSH = Brush.linearGradient(listOf(Color(0xFF1D9BF0), Color(0xFF0284C7)))
private val RING_GOLD_BRUSH = Brush.linearGradient(
  listOf(Color(0xFFFEF08A), Color(0xFFF5C451), Color(0xFFD97706)),
)
private val RING_BLUE_BRUSH = Brush.linearGradient(
  listOf(Color(0xFF7DD3FC), Color(0xFF2AABEE), Color(0xFF0284C7)),
)
private val RING_DUAL_BRUSH = Brush.sweepGradient(
  listOf(
    Color(0xFFFDE047),
    Color(0xFFF59E0B),
    Color(0xFF2AABEE),
    Color(0xFF38BDF8),
    Color(0xFFFDE047),
  ),
)

val LocalDownloadedHeavyAvatars = staticCompositionLocalOf<Set<String>> { emptySet() }
val LocalOnMarkHeavyAvatarDownloaded = staticCompositionLocalOf<(String) -> Unit> { {} }

@Composable
fun CardinalAvatar(
  title: String,
  avatarUrl: String?,
  avatarColor: String?,
  avatarIsHeavy: Boolean = false,
  isOnline: Boolean = false,
  isSavedMessages: Boolean = false,
  isSupportBot: Boolean = false,
  ringStyle: AvatarRingStyle = AvatarRingStyle.NONE,
  size: Dp = 48.dp,
  onlineBorderColor: Color? = null,
  compactListMode: Boolean = false,
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
) {
  val extColors = LocalCardinalColors.current
  val resolvedUrl = remember(avatarUrl) { Formatters.resolveMediaUrl(avatarUrl) }
  val needsHeavyLookup = avatarIsHeavy && !resolvedUrl.isNullOrBlank()
  val userRequestedHeavyFromGlobal =
    if (needsHeavyLookup) resolvedUrl in LocalDownloadedHeavyAvatars.current else false
  val onMarkHeavyDownloaded =
    if (needsHeavyLookup) LocalOnMarkHeavyAvatarDownloaded.current else null
  val dataBitmap =
    if (!resolvedUrl.isNullOrBlank() && resolvedUrl.startsWith("data:image/", ignoreCase = true)) {
      val avatarMaxDim =
        when {
          CardinalApplication.effectiveUltraLowEnd -> 72
          CardinalApplication.effectiveLowRam -> 96
          else -> 128
        }
      rememberDataUriImageBitmap(resolvedUrl, maxDim = avatarMaxDim)
    } else {
      null
    }
  val sessionHeavyState =
    if (needsHeavyLookup) remember(resolvedUrl) { mutableStateOf(false) } else null
  val userRequestedHeavyLoad = (sessionHeavyState?.value == true) || userRequestedHeavyFromGlobal
  val bgColor = remember(avatarColor) { Formatters.parseHexColor(avatarColor, fallback = VerifiedBlue) }
  val useFlatLowRamBg = compactListMode && CardinalApplication.effectiveLowRam
  val avatarBrush =
    remember(bgColor, useFlatLowRamBg) {
      val colorKey = (bgColor.value.toLong()) xor (if (useFlatLowRamBg) 1L else 0L)
      avatarBrushCache.get(colorKey)
        ?: (if (useFlatLowRamBg) {
          SolidColor(bgColor)
        } else {
          Brush.linearGradient(
            colors = listOf(bgColor, bgColor.copy(alpha = 0.78f)),
            start = Offset.Zero,
            end = Offset(140f, 140f),
          )
        }).also { avatarBrushCache.put(colorKey, it) }
    }
  val savedBrush = SAVED_AVATAR_BRUSH
  val supportBotBrush = SUPPORT_BOT_BRUSH
  val effectiveRing =
    if (isSavedMessages || isSupportBot) AvatarRingStyle.BLUE
    else ringStyle

  val hasRing = effectiveRing != AvatarRingStyle.NONE

  val canRequestHeavy =
    onClick == null && !resolvedUrl.isNullOrBlank() && avatarIsHeavy && !userRequestedHeavyLoad
  val shouldLoadImage = !resolvedUrl.isNullOrBlank() && (!avatarIsHeavy || userRequestedHeavyLoad)

  val outerModifier =
    if (onClick != null) {
      modifier
        .minimumInteractiveComponentSize()
        .size(size)
    } else {
      modifier.size(size)
    }

  val clickLayerModifier =
    if (onClick != null) {
      Modifier.fillMaxSize().clip(CircleShape).clickable(onClick = onClick)
    } else {
      Modifier.fillMaxSize()
    }

  val innerRingPad = if (hasRing) (if (size >= 48.dp) 2.5.dp else 2.dp) else 0.dp
  val ringStrokeDp = if (size >= 48.dp) 2.2.dp else 1.8.dp
  val ringBitmap =
    if (hasRing) {
      val density = LocalDensity.current
      val sizePx = with(density) { size.roundToPx().coerceAtLeast(4) }
      val strokePx = with(density) { ringStrokeDp.toPx().coerceAtLeast(1f) }
      remember(effectiveRing, sizePx, strokePx) {
        renderAvatarRingBitmap(sizePx, strokePx, effectiveRing)
      }
    } else null

  Box(modifier = outerModifier, contentAlignment = Alignment.Center) {
    Box(
      modifier =
        if (ringBitmap != null) {
          clickLayerModifier
            .drawBehind {
              drawImage(
                image = ringBitmap,
                dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt()),
              )
            }
            .padding(innerRingPad)
        } else {
          clickLayerModifier
        },
      contentAlignment = Alignment.Center,
    ) {
      if (isSavedMessages) {
        Box(
          modifier = Modifier.fillMaxSize().clip(CircleShape).background(savedBrush),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Default.Bookmark,
            contentDescription = "پیام‌های ذخیره‌شده",
            tint = Color.White,
            modifier = Modifier.size(size * (if (ringBitmap != null) 0.44f else 0.48f)),
          )
        }
      } else {
        CardinalAvatarInner(
          title = title,
          resolvedUrl = resolvedUrl,
          dataBitmap = dataBitmap,
          avatarBrush = if (isSupportBot) supportBotBrush else avatarBrush,
          isSupportBot = isSupportBot,
          shouldLoadImage = shouldLoadImage,
          canRequestHeavy = canRequestHeavy,
          size = if (ringBitmap != null) size - innerRingPad * 2 else size,
          compactListMode = compactListMode,
          onRequestHeavy = {
            sessionHeavyState?.value = true
            if (!resolvedUrl.isNullOrBlank()) onMarkHeavyDownloaded?.invoke(resolvedUrl)
          },
        )
      }
    }

    if (isOnline && !isSavedMessages) {
      // In RTL, BottomEnd aligns to the bottom-LEFT corner of the avatar.
      // Drawn outside the clipped avatar layer with higher zIndex so it is never clipped.
      val dotSize = if (size >= 48.dp) 14.dp else (size * 0.28f).coerceAtLeast(10.dp)
      Box(
        modifier =
          Modifier.align(Alignment.BottomEnd)
            .zIndex(2f)
            .size(dotSize)
            .background(onlineBorderColor ?: extColors.listBackground, CircleShape)
            .padding(2.dp)
            .background(OnlineEmerald, CircleShape)
      )
    }
  }
}

@Composable
private fun CardinalAvatarInner(
  title: String,
  resolvedUrl: String?,
  dataBitmap: ImageBitmap?,
  avatarBrush: Brush,
  isSupportBot: Boolean = false,
  shouldLoadImage: Boolean,
  canRequestHeavy: Boolean,
  size: Dp,
  compactListMode: Boolean = false,
  onRequestHeavy: () -> Unit,
) {
  val context = LocalContext.current
  val initials = remember(title) { Formatters.chatInitials(title) }
  Box(
    modifier =
      Modifier.fillMaxSize()
        .clip(CircleShape)
        .background(avatarBrush)
        .let { mod -> if (canRequestHeavy) mod.clickable(onClick = onRequestHeavy) else mod },
    contentAlignment = Alignment.Center,
  ) {
    // Always render initials or support shield icon underneath so avatar is never a blank circle.
    if (isSupportBot) {
      Icon(
        imageVector = Icons.Default.VerifiedUser,
        contentDescription = title,
        tint = Color.White,
        modifier = Modifier.size((size * 0.52f).coerceAtLeast(14.dp)),
      )
    } else {
      Text(
        text = initials,
        color = Color.White,
        fontWeight = FontWeight.Bold,
        fontSize = (size.value * if (initials.length > 1) 0.30f else 0.38f).sp,
        maxLines = 1,
      )
    }

    if (shouldLoadImage && dataBitmap != null && dataBitmap.width > 1 && dataBitmap.height > 1) {
      Image(
        bitmap = dataBitmap,
        contentDescription = title,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    } else if (shouldLoadImage && resolvedUrl != null) {
      val lowRamOrCompact = compactListMode || CardinalApplication.effectiveLowRam
      val ultraLite = CardinalApplication.effectiveUltraLowEnd
      val decodePx = with(LocalDensity.current) { size.roundToPx().coerceAtLeast(32) }
      val targetPx =
        when {
          ultraLite -> decodePx.coerceAtMost(72)
          lowRamOrCompact -> decodePx.coerceAtMost(if (CardinalApplication.effectiveLowRam) 96 else 144)
          size <= 64.dp -> 144
          else -> decodePx
        }
      val cacheKey = "${resolvedUrl}_${targetPx}"
      val scrollQuery = LocalIsChatScrolling.current
      val canLoadImmediately =
        remember(cacheKey, context, lowRamOrCompact) {
          if (!lowRamOrCompact) {
            true
          } else {
            val isMemCached =
              Coil.imageLoader(context).memoryCache?.get(MemoryCache.Key(cacheKey)) != null
            isMemCached || !scrollQuery()
          }
        }
      var allowDecode by remember(cacheKey, canLoadImmediately) {
        mutableStateOf(canLoadImmediately)
      }
      if (!allowDecode) {
        LaunchedEffect(cacheKey, scrollQuery) {
          snapshotFlow { !scrollQuery() }.first { it }
          allowDecode = true
        }
      }
      if (allowDecode) {
        val imageRequest =
          remember(resolvedUrl, cacheKey, context, targetPx, lowRamOrCompact) {
            ImageRequest.Builder(context)
              .data(resolvedUrl)
              .memoryCacheKey(cacheKey)
              .size(coil.size.Size(targetPx, targetPx))
              .precision(Precision.EXACT)
              .bitmapConfig(if (lowRamOrCompact) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888)
              .crossfade(false)
              .build()
          }
        AsyncImage(
          model = imageRequest,
          contentDescription = title,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }

    if (canRequestHeavy) {
      Box(
        modifier =
          Modifier.align(Alignment.BottomEnd)
            .size(18.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.72f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Default.Download,
          contentDescription = "بارگذاری آواتار",
          tint = Color.White,
          modifier = Modifier.size(11.dp),
        )
      }
    }
  }
}

/**
 * High-contrast non-overlapping wide aspect delivery ticks (24x15 ratio) per Cardinal v3.4.1 spec.
 * - [inOutgoingBubble] = true renders Micro-Pill background for `read` ticks on any of the 6 chat themes.
 * - [isSelected] = true applies Home selected-row pill contrast.
 */
@Composable
fun DeliveryTicks(
  status: String?,
  tintRead: Color = ReadTickBlue,
  tintDefault: Color,
  inOutgoingBubble: Boolean = false,
  isDarkTheme: Boolean = true,
  isSelected: Boolean = false,
) {
  when (status) {
    "sending" ->
      Icon(
        imageVector = Icons.Default.Schedule,
        contentDescription = "در حال ارسال",
        tint = if (inOutgoingBubble) {
          if (isDarkTheme) Color(0xB8FFFFFF) else Color(0xFF475569)
        } else Color(0xFF94A3B8),
        modifier = Modifier.size(13.dp),
      )
    "failed" ->
      Icon(
        imageVector = Icons.Default.WarningAmber,
        contentDescription = "ارسال ناموفق — برای تلاش مجدد بزنید",
        tint = BannedRed,
        modifier = Modifier.size(15.dp),
      )
    "read" -> {
      val pillBg: Color?
      val pillBorder: Color?
      val tickColor: Color
      when {
        inOutgoingBubble && isDarkTheme -> {
          tickColor = Color(0xFF5EE7FF)
          pillBg = Color(0x6B080F1E)
          pillBorder = Color(0x5C5EE7FF)
        }
        inOutgoingBubble && !isDarkTheme -> {
          tickColor = Color(0xFF0077E6)
          pillBg = Color(0xD1FFFFFF)
          pillBorder = Color(0x570077E6)
        }
        isSelected -> {
          tickColor = Color(0xFF67E8F9)
          pillBg = Color(0x5C080F1E)
          pillBorder = Color(0x4D67E8F9)
        }
        else -> {
          tickColor = if (isDarkTheme) Color(0xFF38BDF8) else Color(0xFF0284C7)
          pillBg = null
          pillBorder = null
        }
      }
      if (pillBg != null) {
        CachedTickImage(
          isDouble = true,
          color = tickColor,
          pillBg = pillBg,
          pillBorder = pillBorder,
        )
      } else {
        CachedTickImage(isDouble = true, color = tickColor)
      }
    }
    "delivered" -> {
      val color = if (inOutgoingBubble) {
        if (isDarkTheme) Color(0xD9FFFFFF) else Color(0xFF475569)
      } else tintDefault
      CachedTickImage(isDouble = true, color = color)
    }
    "sent" -> {
      val color = if (inOutgoingBubble) {
        if (isDarkTheme) Color(0xC7FFFFFF) else Color(0xFF475569)
      } else tintDefault
      CachedTickImage(isDouble = false, color = color)
    }
  }
}

private data class DeliveryTickCacheKey(
  val isDouble: Boolean,
  val color: Long,
  val pillBg: Long,
  val pillBorder: Long,
  val wPx: Int,
  val hPx: Int,
  val borderPx: Int,
)

private val deliveryTickBitmapCache = LruCache<DeliveryTickCacheKey, ImageBitmap>(32)

private fun renderDeliveryTickBitmap(
  isDouble: Boolean,
  color: Color,
  pillBg: Color?,
  pillBorder: Color?,
  wPx: Int,
  hPx: Int,
  padHPx: Float,
  padVPx: Float,
  borderPx: Float,
): ImageBitmap {
  val key =
    DeliveryTickCacheKey(
      isDouble = isDouble,
      color = color.value.toLong(),
      pillBg = pillBg?.value?.toLong() ?: 0L,
      pillBorder = pillBorder?.value?.toLong() ?: 0L,
      wPx = wPx,
      hPx = hPx,
      borderPx = borderPx.toInt(),
    )
  deliveryTickBitmapCache.get(key)?.let { return it }
  val safeW = wPx.coerceAtLeast(1)
  val safeH = hPx.coerceAtLeast(1)
  val bitmap = ImageBitmap(safeW, safeH)
  val canvas = Canvas(bitmap)
  val drawScope = CanvasDrawScope()
  drawScope.draw(
    density = androidx.compose.ui.unit.Density(1f),
    layoutDirection = LayoutDirection.Ltr,
    canvas = canvas,
    size = Size(safeW.toFloat(), safeH.toFloat()),
  ) {
    val w = size.width
    val h = size.height
    if (pillBg != null) {
      val cr = CornerRadius(h / 2f, h / 2f)
      drawRoundRect(color = pillBg, cornerRadius = cr)
      if (pillBorder != null && borderPx > 0f) {
        val half = borderPx * 0.5f
        drawRoundRect(
          color = pillBorder,
          topLeft = Offset(half, half),
          size = Size((w - borderPx).coerceAtLeast(1f), (h - borderPx).coerceAtLeast(1f)),
          cornerRadius = CornerRadius(((h - borderPx) / 2f).coerceAtLeast(0f)),
          style = Stroke(width = borderPx),
        )
      }
    }
    val innerW = (w - padHPx * 2f).coerceAtLeast(1f)
    val innerH = (h - padVPx * 2f).coerceAtLeast(1f)
    if (isDouble) {
      val sx = innerW / 24f
      val sy = innerH / 16f
      val first = Path().apply {
        moveTo(padHPx + 1.8f * sx, padVPx + 8.6f * sy)
        lineTo(padHPx + 5.6f * sx, padVPx + 12.4f * sy)
        lineTo(padHPx + 13.6f * sx, padVPx + 3.8f * sy)
      }
      val second = Path().apply {
        moveTo(padHPx + 9.8f * sx, padVPx + 9.2f * sy)
        lineTo(padHPx + 12.8f * sx, padVPx + 12.4f * sy)
        lineTo(padHPx + 21.4f * sx, padVPx + 3.8f * sy)
      }
      val stroke = Stroke(width = 2.35f * minOf(sx, sy), cap = StrokeCap.Round, join = StrokeJoin.Round)
      drawPath(path = first, color = color, style = stroke)
      drawPath(path = second, color = color, style = stroke)
    } else {
      val sx = innerW / 16f
      val sy = innerH / 16f
      val path = Path().apply {
        moveTo(padHPx + 2.6f * sx, padVPx + 8.6f * sy)
        lineTo(padHPx + 6.4f * sx, padVPx + 12.4f * sy)
        lineTo(padHPx + 13.8f * sx, padVPx + 4.2f * sy)
      }
      val stroke = Stroke(width = 2.4f * sx.coerceAtLeast(sy), cap = StrokeCap.Round, join = StrokeJoin.Round)
      drawPath(path = path, color = color, style = stroke)
    }
  }
  deliveryTickBitmapCache.put(key, bitmap)
  return bitmap
}

@Composable
private fun CachedTickImage(
  isDouble: Boolean,
  color: Color,
  pillBg: Color? = null,
  pillBorder: Color? = null,
  modifier: Modifier = Modifier,
) {
  val density = LocalDensity.current
  val hasPill = pillBg != null
  val padH = if (hasPill) 5.dp else 0.dp
  val padV = if (hasPill) 1.5.dp else 0.dp
  val totalW = (if (isDouble) 20.dp else 14.dp) + padH * 2
  val totalH = 13.dp + padV * 2
  val wPx = with(density) { totalW.roundToPx().coerceAtLeast(1) }
  val hPx = with(density) { totalH.roundToPx().coerceAtLeast(1) }
  val padHPx = with(density) { padH.toPx() }
  val padVPx = with(density) { padV.toPx() }
  val borderPx = if (pillBorder != null) with(density) { 0.8.dp.toPx() } else 0f
  val bitmap =
    remember(isDouble, color, pillBg, pillBorder, wPx, hPx, borderPx) {
      renderDeliveryTickBitmap(
        isDouble = isDouble,
        color = color,
        pillBg = pillBg,
        pillBorder = pillBorder,
        wPx = wPx,
        hPx = hPx,
        padHPx = padHPx,
        padVPx = padVPx,
        borderPx = borderPx,
      )
    }
  Image(
    bitmap = bitmap,
    contentDescription = null,
    modifier = modifier.size(width = totalW, height = totalH),
  )
}

@Composable
fun SettingsIconBadge(
  icon: ImageVector,
  tint: Color,
  size: Dp = 36.dp,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier =
      modifier
        .size(size)
        .clip(RoundedCornerShape(10.dp))
        .background(tint.copy(alpha = 0.14f)),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = tint,
      modifier = Modifier.size(size * 0.56f),
    )
  }
}

@Composable
fun CardinalSectionCard(
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val shape = RoundedCornerShape(14.dp)
  if (onClick != null) {
    Surface(
      onClick = onClick,
      shape = shape,
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 0.dp,
      shadowElevation = 0.dp,
      modifier = modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(16.dp), content = content)
    }
  } else {
    Surface(
      shape = shape,
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 0.dp,
      shadowElevation = 0.dp,
      modifier = modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(16.dp), content = content)
    }
  }
}

@Composable
fun CardinalGroupedSection(
  modifier: Modifier = Modifier,
  content: @Composable ColumnScope.() -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(0.dp),
    color = MaterialTheme.colorScheme.surface,
    shadowElevation = 0.dp,
    tonalElevation = 0.dp,
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(content = content)
  }
}

@Composable
fun CardinalRowDivider(startIndent: Dp = 80.dp) {
  val extColors = LocalCardinalColors.current
  HorizontalDivider(
    thickness = 0.5.dp,
    color = extColors.divider,
    modifier = Modifier.padding(start = startIndent),
  )
}

@Composable
fun HeroQuickActionButton(
  icon: ImageVector,
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val extColors = LocalCardinalColors.current
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(12.dp),
    color = if (extColors.isDark) Color(0xFF232934) else extColors.groupedBackground,
    modifier = modifier.heightIn(min = 60.dp),
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = extColors.accentText,
        modifier = Modifier.size(21.dp),
      )
      Spacer(modifier = Modifier.height(5.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = extColors.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun CardinalTypingDots(
  color: Color = MaterialTheme.colorScheme.primary,
  modifier: Modifier = Modifier,
) {
  if (CardinalApplication.effectiveLowRam) {
    var step by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
      while (true) {
        delay(450L)
        step = (step + 1) % 3
      }
    }
    Row(
      modifier = modifier,
      horizontalArrangement = Arrangement.spacedBy(3.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      repeat(3) { index ->
        Box(
          modifier =
            Modifier.size(5.dp)
              .clip(CircleShape)
              .background(if (index == step) color else color.copy(alpha = 0.3f))
        )
      }
    }
    return
  }

  val transition = rememberInfiniteTransition(label = "typingDots")
  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(3.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    repeat(3) { index ->
      val alpha by
        transition.animateFloat(
          initialValue = 0.25f,
          targetValue = 1f,
          animationSpec =
            infiniteRepeatable(
              animation = tween(durationMillis = 520, delayMillis = index * 140),
              repeatMode = RepeatMode.Reverse,
            ),
          label = "dot_$index",
        )
      Box(
        modifier =
          Modifier.size(5.dp)
            .graphicsLayer { this.alpha = alpha }
            .clip(CircleShape)
            .background(color)
      )
    }
  }
}

@Composable
fun ShimmerChatListPlaceholder(count: Int = 6) {
  val lowRamPlaceholder = CardinalApplication.effectiveLowRam
  val shimmerColor = MaterialTheme.colorScheme.surfaceVariant
  val containerModifier =
    if (lowRamPlaceholder) {
      Modifier.fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp)
        .graphicsLayer { this.alpha = 0.45f }
    } else {
      val transition = rememberInfiniteTransition(label = "shimmer")
      val alpha by
        transition.animateFloat(
          initialValue = 0.25f,
          targetValue = 0.65f,
          animationSpec =
            infiniteRepeatable(
              animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
              repeatMode = RepeatMode.Reverse,
            ),
          label = "shimmerAlpha",
        )
      Modifier.fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp)
        .graphicsLayer { this.alpha = alpha }
    }

  Column(modifier = containerModifier) {
    repeat(count) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Box(modifier = Modifier.size(54.dp).clip(CircleShape).background(shimmerColor))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Box(
              modifier =
                Modifier.fillMaxWidth(0.45f)
                  .height(14.dp)
                  .clip(RoundedCornerShape(6.dp))
                  .background(shimmerColor)
            )
            Box(
              modifier =
                Modifier.width(40.dp)
                  .height(11.dp)
                  .clip(RoundedCornerShape(6.dp))
                  .background(shimmerColor)
            )
          }
          Box(
            modifier =
              Modifier.fillMaxWidth(0.75f)
                .height(12.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(shimmerColor)
          )
        }
      }
    }
  }
}

@Composable
fun CardinalSoftTextField(
  value: String,
  onValueChange: (String) -> Unit,
  placeholder: String,
  leadingIcon: ImageVector? = null,
  trailingContent: (@Composable () -> Unit)? = null,
  visualTransformation: VisualTransformation = VisualTransformation.None,
  keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
  keyboardActions: KeyboardActions = KeyboardActions.Default,
  isError: Boolean = false,
  errorText: String? = null,
  singleLine: Boolean = true,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
      border =
        BorderStroke(
          0.75.dp,
          if (isError) MaterialTheme.colorScheme.error.copy(alpha = 0.8f)
          else MaterialTheme.colorScheme.outline,
        ),
    ) {
      val verticalPad = if (trailingContent != null) 4.dp else 13.dp
      val startPad = 14.dp
      val endPad = if (trailingContent != null) 4.dp else 14.dp
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .heightIn(min = 50.dp)
            .padding(start = startPad, end = endPad, top = verticalPad, bottom = verticalPad),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (leadingIcon != null) {
          Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint =
              if (isError) MaterialTheme.colorScheme.error
              else MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
            modifier = Modifier.size(20.dp),
          )
          Spacer(modifier = Modifier.width(10.dp))
        }
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
          if (value.isEmpty()) {
            Text(
              text = placeholder,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            textStyle =
              MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface
              ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        if (trailingContent != null) {
          trailingContent()
        }
      }
    }
    if (!errorText.isNullOrBlank()) {
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = errorText,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(horizontal = 6.dp),
      )
    }
  }
}

private val UPLOADING_DEFAULT_WAVEFORM =
  listOf(22, 35, 58, 42, 75, 62, 38, 84, 52, 40, 68, 90, 56, 30, 48, 72, 60, 44, 80, 50, 34, 66, 78, 46, 28, 54, 40, 24)

/**
 * Optimistic uploading media/voice bubble with circular progress ring, cancel (X), and retry/discard states.
 */
@Composable
fun UploadingMediaBubbleCard(
  uploadState: com.example.ui.viewmodel.PendingMediaUploadState,
  textColor: Color = MaterialTheme.colorScheme.onSurface,
  metaColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
  isInOutgoingBubble: Boolean = true,
  onCancel: () -> Unit,
  onRetry: () -> Unit,
  onDiscard: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val extColors = LocalCardinalColors.current
  val isVisual =
    uploadState.messageType == "image_link" ||
      uploadState.messageType == "video_link" ||
      uploadState.messageType == "gif_link" ||
      uploadState.isGif
  val isVideo = uploadState.messageType == "video_link"
  val animatedProgress by
    animateFloatAsState(
      targetValue = uploadState.progress.coerceIn(0.03f, 1f),
      animationSpec = tween(durationMillis = 120),
      label = "uploadProgressAnim",
    )
  val pct = (uploadState.progress.coerceIn(0f, 1f) * 100f).toInt()
  val pctLabel =
    if (uploadState.progress >= 0.99f) "در حال ثبت..."
    else "${Formatters.formatInt(pct)}٪"
  val sizeText = Formatters.formatBytes(uploadState.sizeBytes.takeIf { it > 0L })

  if (isVisual) {
    val density = LocalDensity.current
    val targetPx = remember(density) { with(density) { 260.dp.roundToPx() }.coerceIn(240, 640) }
    val modelData: Any? = uploadState.localUri ?: uploadState.localFile
    val imgReq =
      remember(modelData, context, targetPx) {
        modelData?.let {
          ImageRequest.Builder(context)
            .data(it)
            .size(targetPx, targetPx)
            .precision(Precision.INEXACT)
            .crossfade(false)
            .build()
        }
      }

    Box(
      modifier =
        modifier
          .fillMaxWidth()
          .height(230.dp)
          .clip(RoundedCornerShape(14.dp))
          .background(if (extColors.isDark) Color(0xFF1A2230) else Color(0xFFDCE3EC)),
      contentAlignment = Alignment.Center,
    ) {
      if (imgReq != null) {
        AsyncImage(
          model = imgReq,
          contentDescription = uploadState.filename,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
      } else {
        Icon(
          imageVector = if (isVideo) Icons.Rounded.Videocam else Icons.Default.Image,
          contentDescription = null,
          tint = Color.White.copy(alpha = 0.7f),
          modifier = Modifier.size(44.dp),
        )
      }

      // Soft dark scrim for readable progress ring & cancel icon
      Box(
        modifier =
          Modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = if (uploadState.isFailed) 0.52f else 0.34f))
      )

      if (isVideo) {
        Row(
          modifier =
            Modifier.align(Alignment.TopStart)
              .padding(8.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(Color.Black.copy(alpha = 0.58f))
              .padding(horizontal = 7.dp, vertical = 3.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Videocam,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text = if (sizeText.isNotEmpty()) "ویدیو • $sizeText" else "ویدیو",
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
          )
        }
      }

      if (uploadState.isFailed) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.padding(horizontal = 14.dp),
        ) {
          Box(
            modifier =
              Modifier.size(56.dp)
                .clip(CircleShape)
                .background(Color(0xD90F172A))
                .clickable(onClick = onRetry),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.Refresh,
              contentDescription = "تلاش مجدد",
              tint = Color.White,
              modifier = Modifier.size(28.dp),
            )
          }
          Surface(
            color = Color(0xCC0F172A),
            shape = RoundedCornerShape(10.dp),
          ) {
            Text(
              text = uploadState.errorMessage ?: "ارسال ناموفق بود",
              color = Color.White,
              style = MaterialTheme.typography.labelSmall,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
              onClick = onRetry,
              color = extColors.accent,
              shape = RoundedCornerShape(999.dp),
            ) {
              Text(
                text = "تلاش مجدد",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              )
            }
            Surface(
              onClick = onDiscard,
              color = Color(0xCCDC2626),
              shape = RoundedCornerShape(999.dp),
            ) {
              Text(
                text = "حذف",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              )
            }
          }
        }
      } else {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Box(
            modifier =
              Modifier.size(58.dp)
                .clip(CircleShape)
                .background(Color(0xB80F172A))
                .clickable(onClick = onCancel),
            contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator(
              progress = { animatedProgress },
              color = Color.White,
              trackColor = Color.White.copy(alpha = 0.24f),
              strokeWidth = 3.dp,
              modifier = Modifier.size(48.dp),
            )
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = "لغو ارسال",
              tint = Color.White,
              modifier = Modifier.size(22.dp),
            )
          }
          Surface(
            color = Color(0xB80F172A),
            shape = RoundedCornerShape(999.dp),
          ) {
            Text(
              text =
                if (sizeText.isNotEmpty() && uploadState.progress < 0.99f) "$pctLabel • $sizeText"
                else pctLabel,
              color = Color.White,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            )
          }
        }
      }
    }
  } else {
    // Voice / Audio / File uploading card
    val accentTint =
      if (isInOutgoingBubble) {
        if (extColors.isDark) Color(0xFF7DD3FC) else extColors.accent
      } else {
        extColors.accent
      }
    val containerBg =
      if (isInOutgoingBubble) textColor.copy(alpha = 0.08f)
      else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    val buttonBg =
      if (uploadState.isFailed) Color(0xFFEF4444).copy(alpha = 0.18f)
      else accentTint.copy(alpha = 0.18f)

    Surface(
      shape = RoundedCornerShape(12.dp),
      color = containerBg,
      modifier = modifier.widthIn(min = 216.dp, max = 286.dp),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        // 48dp touch target around circular progress / cancel / retry button
        Box(
          modifier =
            Modifier.size(48.dp)
              .clip(CircleShape)
              .clickable(onClick = if (uploadState.isFailed) onRetry else onCancel),
          contentAlignment = Alignment.Center,
        ) {
          Box(
            modifier =
              Modifier.size(44.dp)
                .clip(CircleShape)
                .background(buttonBg),
            contentAlignment = Alignment.Center,
          ) {
            if (uploadState.isFailed) {
              Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = "تلاش مجدد",
                tint = Color(0xFFEF4444),
                modifier = Modifier.size(22.dp),
              )
            } else {
              CircularProgressIndicator(
                progress = { animatedProgress },
                color = if (isInOutgoingBubble) textColor else accentTint,
                trackColor = (if (isInOutgoingBubble) textColor else accentTint).copy(alpha = 0.24f),
                strokeWidth = 2.6.dp,
                modifier = Modifier.size(38.dp),
              )
              Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "لغو ارسال",
                tint = if (isInOutgoingBubble) textColor else accentTint,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          if (uploadState.isVoice) {
            val bars =
              remember(uploadState.waveform) {
                val raw = uploadState.waveform
                if (raw.isNullOrEmpty()) UPLOADING_DEFAULT_WAVEFORM
                else if (raw.size == 28) raw
                else List(28) { i ->
                  val idx = ((i.toFloat() / 27f) * (raw.size - 1)).toInt().coerceIn(0, raw.lastIndex)
                  raw[idx].coerceIn(10, 100)
                }
              }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
              Canvas(modifier = Modifier.fillMaxWidth().height(22.dp)) {
                val count = bars.size
                val gap = 2.dp.toPx()
                val totalGap = gap * (count - 1)
                val barW = ((size.width - totalGap) / count.toFloat()).coerceAtLeast(1.5.dp.toPx())
                val corner = CornerRadius(barW / 2f, barW / 2f)
                for (i in 0 until count) {
                  val amp = bars[i].coerceIn(10, 100) / 100f
                  val h = (size.height * (0.20f + 0.80f * amp)).coerceAtLeast(3.dp.toPx())
                  val frac = (i + 0.5f) / count.toFloat()
                  val color =
                    if (!uploadState.isFailed && frac <= animatedProgress) accentTint
                    else textColor.copy(alpha = 0.28f)
                  drawRoundRect(
                    color = color,
                    topLeft = Offset(i * (barW + gap), (size.height - h) / 2f),
                    size = Size(barW, h),
                    cornerRadius = corner,
                  )
                }
              }
            }
          } else {
            Text(
              text = uploadState.filename,
              style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp),
              color = textColor,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          val subLine =
            when {
              uploadState.isFailed -> uploadState.errorMessage ?: "ارسال ناموفق بود"
              uploadState.progress >= 0.99f ->
                if (uploadState.isVoice) "در حال ثبت پیام صوتی..." else "در حال ثبت فایل..."
              sizeText.isNotEmpty() -> "در حال ارسال... $pctLabel • $sizeText"
              else -> "در حال ارسال... $pctLabel"
            }
          Text(
            text = subLine,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = if (uploadState.isFailed) Color(0xFFEF4444) else metaColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )

          if (uploadState.isFailed) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "تلاش مجدد",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = accentTint,
                modifier = Modifier.clickable(onClick = onRetry).padding(vertical = 2.dp),
              )
              Text(
                text = "حذف",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFEF4444),
                modifier = Modifier.clickable(onClick = onDiscard).padding(vertical = 2.dp),
              )
            }
          }
        }
      }
    }
  }
}

/**
 * Link-Only & Zero Auto-Download Media Card (Section 3.1 & 6.4 ج).
 */
@Composable
fun LinkMediaCard(
  media: MediaDto,
  textColor: Color = MaterialTheme.colorScheme.onSurface,
  metaColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
  isInOutgoingBubble: Boolean = false,
  messageId: Long? = null,
  chatTitle: String? = null,
  modifier: Modifier = Modifier,
  downloadedRecordOverride: DownloadedFileRecord? = null,
  downloadTaskStateOverride: DownloadState? = null,
  isGifSavedOverride: Boolean? = null,
  downloadPrefsOverride: DownloadPreferences? = null,
  useHoistedState: Boolean = false,
  forcedWidth: Dp? = null,
  hasCaptionOrHeader: Boolean = false,
) {
  if (media.isAudioOrVoice) {
    VoiceMessageCard(
      messageId = messageId ?: media.url.hashCode().toLong(),
      media = media,
      isInOutgoingBubble = isInOutgoingBubble,
      textColor = textColor,
      metaColor = metaColor,
      chatTitle = chatTitle,
      modifier = modifier,
      downloadPrefsOverride = downloadPrefsOverride,
      useHoistedState = useHoistedState,
    )
    return
  }

  val context = LocalContext.current
  val app = remember(context) { context.applicationContext as CardinalApplication }
  val downloadManager = app.downloadManager
  val scope = rememberCoroutineScope()
  @Suppress("DEPRECATION")
  val clipboard = LocalClipboardManager.current
  val safeMediaUrl = remember(media.url) { Formatters.resolveMediaUrl(media.url) ?: media.url }
  if (!media.thumb.isNullOrBlank()) {
    remember(safeMediaUrl, media.thumb) {
      BlurredThumbBitmapCache.putRawThumb(safeMediaUrl, media.thumb)
      true
    }
  }
  media.declaredAspectRatio?.let { ratio ->
    remember(safeMediaUrl, ratio) {
      MediaAspectRatioCache.put(safeMediaUrl, ratio)
      true
    }
  }

  val isFileMode = media.type.equals("file", ignoreCase = true) && !media.isVoice
  val isGif = !isFileMode && media.isGifMedia
  val isVideoFile =
    !isFileMode &&
      (media.type.equals("video", ignoreCase = true) ||
        media.mime?.lowercase()?.startsWith("video/") == true)
  val isImage = !isFileMode && !isGif && !isVideoFile && media.type.equals("image", ignoreCase = true)
  val isVideo = !isFileMode && !isGif && isVideoFile
  val category = remember(media) { CardinalDownloadManager.resolveCategory(media) }

  val taskState by
    if (downloadTaskStateOverride != null) {
      remember(downloadTaskStateOverride) { mutableStateOf<DownloadState?>(downloadTaskStateOverride) }
    } else {
      remember(safeMediaUrl, downloadManager) {
        downloadManager.activeTasksFlow.map { it[safeMediaUrl] }.distinctUntilChanged()
      }.collectAsStateWithLifecycle(initialValue = downloadManager.activeTasksFlow.value[safeMediaUrl])
    }
  val downloadedRecordState by
    if (downloadedRecordOverride != null) {
      remember(downloadedRecordOverride) { mutableStateOf<DownloadedFileRecord?>(downloadedRecordOverride) }
    } else {
      remember(safeMediaUrl, downloadManager) {
        downloadManager.observeRecord(safeMediaUrl)
      }.collectAsStateWithLifecycle(initialValue = downloadManager.getDownloadedRecord(safeMediaUrl))
    }
  val downloadedRecord = downloadedRecordState
  val downloadPrefs: DownloadPreferences =
    if (useHoistedState && downloadPrefsOverride != null) {
      downloadPrefsOverride
    } else {
      val prefs by app.downloadPrefsState.collectAsStateWithLifecycle()
      prefs
    }
  val isGifSavedState: Boolean =
    if (!isGif) {
      false
    } else if (isGifSavedOverride != null) {
      isGifSavedOverride
    } else {
      val saved by
        remember(safeMediaUrl, app.gifRepository) {
          app.gifRepository.savedGifsFlow
            .map { list -> list.any { it.url == safeMediaUrl } }
            .distinctUntilChanged()
        }.collectAsStateWithLifecycle(
          initialValue = app.gifRepository.savedGifsFlow.value.any { it.url == safeMediaUrl }
        )
      saved
    }

  val isDownloading = taskState is DownloadState.Downloading
  val downloadingInfo = taskState as? DownloadState.Downloading
  val failedInfo = taskState as? DownloadState.Failed
  val networkType by rememberCardinalNetworkType()
  val localFile =
    remember(downloadedRecord?.localPath, downloadManager) {
      downloadedRecord?.localPath?.takeIf { downloadManager.isFilePresentFast(it) }?.let { File(it) }
    }
  val isVideoGifFlag =
    isGif &&
      (media.type.equals("video", ignoreCase = true) ||
        media.mime?.lowercase()?.startsWith("video/") == true)
  // A photo is ONLY revealed when actually downloaded locally (or is an inline data: URI).
  // NEVER fetch the full remote image URL directly inside AsyncImage before download!
  val isInlineDataUri =
    remember(safeMediaUrl) { safeMediaUrl.startsWith("data:image/", ignoreCase = true) }
  val canAutoDownloadImg =
    isImage && NetworkPolicyHelper.shouldAutoDownloadImage(downloadPrefs, networkType, media.sizeBytes)
  val isRevealed = (downloadedRecord != null && localFile != null) || isInlineDataUri

  var fetchedThumb by remember(safeMediaUrl, media.thumb) {
    mutableStateOf(
      media.thumb?.takeIf { it.startsWith("data:image/", ignoreCase = true) }
        ?: BlurredThumbBitmapCache.getRawThumb(safeMediaUrl)
    )
  }
  var fetchedRatio by remember(safeMediaUrl) { mutableFloatStateOf(0f) }
  val effectiveThumb =
    media.thumb?.takeIf { it.startsWith("data:image/", ignoreCase = true) } ?: fetchedThumb

  LaunchedEffect(messageId, safeMediaUrl, effectiveThumb, isRevealed, isImage, isVideo, isGif) {
    val isEligibleForServerThumb =
      (isImage || isVideo || isGif) &&
        effectiveThumb.isNullOrBlank() &&
        messageId != null &&
        messageId > 0L &&
        (!isRevealed || isVideo || isGif)
    if (isEligibleForServerThumb) {
      val res =
        RemoteMicroThumbFetcher.fetchIfNeeded(
          context = context,
          repo = app.repository,
          msgId = messageId,
          mediaUrl = safeMediaUrl,
        )
      if (res != null) {
        if (!res.thumb.isNullOrBlank()) fetchedThumb = res.thumb
        if (res.width != null && res.height != null && res.width > 0 && res.height > 0) {
          fetchedRatio = res.width.toFloat() / res.height.toFloat()
        }
      }
    }
  }

  LaunchedEffect(localFile?.absolutePath, messageId, effectiveThumb, isVideo, isGif, isImage, isVideoGifFlag) {
    val file = localFile ?: return@LaunchedEffect
    val path = file.absolutePath
    if (effectiveThumb.isNullOrBlank() && (isVideo || isGif || isImage)) {
      if (RemoteMicroThumbFetcher.markLocalExtractAttempted(path)) {
        val meta =
          withContext(Dispatchers.IO) {
            MediaThumbnailGenerator.extractFromFile(file, isVideo = isVideo || isVideoGifFlag)
          }
        if (meta.width != null && meta.height != null && meta.width > 0 && meta.height > 0) {
          MediaAspectRatioCache.putDimensions(safeMediaUrl, meta.width, meta.height)
          fetchedRatio = meta.width.toFloat() / meta.height.toFloat()
        }
        val thumbUri = meta.thumbDataUri
        if (!thumbUri.isNullOrBlank()) {
          fetchedThumb = thumbUri
          BlurredThumbBitmapCache.putRawThumb(safeMediaUrl, thumbUri)
          if (messageId != null && messageId > 0L) {
            RemoteMicroThumbFetcher.saveLocalCache(context, messageId, thumbUri, meta.width, meta.height)
            if (RemoteMicroThumbFetcher.markUploadAttempted(messageId)) {
              app.repository.saveMediaMicroThumb(messageId, thumbUri, meta.width, meta.height)
            }
          }
        }
      }
    } else if (!isVideo && !isVideoGifFlag && MediaAspectRatioCache.get(safeMediaUrl) == null) {
      val localRatio =
        withContext(Dispatchers.IO) {
          MediaAspectRatioCache.resolveSyncRatio(
            url = safeMediaUrl,
            media = media,
            localFile = file,
            isVideo = false,
          )
        }
      if (localRatio != null && localRatio > 0f) {
        fetchedRatio = localRatio
      }
    }
  }

  LaunchedEffect(safeMediaUrl, isImage, canAutoDownloadImg, isRevealed, isDownloading, failedInfo) {
    if (isImage && canAutoDownloadImg && !isRevealed && !isDownloading && failedInfo == null) {
      downloadManager.download(
        url = safeMediaUrl,
        suggestedFileName = media.filename,
        mimeType = media.mime,
        category = category,
        chatTitle = chatTitle,
      )
    }
  }

  var showLightbox by remember { mutableStateOf(false) }
  var showVideoPlayer by remember { mutableStateOf(false) }
  var showWebView by remember { mutableStateOf(false) }
  val canOpenWebView = remember(safeMediaUrl) { isSafeHttpUrl(safeMediaUrl) }
  val openEyeMode: () -> Unit = {
    if (!openInChromeCustomTab(context, safeMediaUrl)) {
      showWebView = true
    }
  }

  val startDownloadAndMaybeOpen: (Boolean) -> Unit = { autoOpenVideo ->
    scope.launch {
      val result =
        downloadManager.download(
          url = safeMediaUrl,
          suggestedFileName = media.filename,
          mimeType = media.mime,
          category = category,
          chatTitle = chatTitle,
        )
      if (result is DownloadState.Completed && autoOpenVideo && isVideo) {
        showVideoPlayer = true
      }
    }
  }

  if (isGif) {
    val isVideoGif = isVideoGifFlag
    val sizeText = Formatters.formatBytes(media.sizeBytes).ifBlank { null }
    val isGifSaved = isGifSavedState
    var userTappedToPlayGif by remember(safeMediaUrl, downloadPrefs.autoPlayGifs) { mutableStateOf(false) }
    var gifError by remember(safeMediaUrl) { mutableStateOf(false) }
    var retryKey by remember(safeMediaUrl) { mutableIntStateOf(0) }

    val downloadedGifFile = localFile
    val isDownloaded = downloadedGifFile != null
    val stableGifCacheKey =
      remember(safeMediaUrl, retryKey) { "${safeMediaUrl}_loop_$retryKey" }
    val isGifInMemCache =
      remember(stableGifCacheKey, context) {
        Coil.imageLoader(context).memoryCache?.get(MemoryCache.Key(stableGifCacheKey)) != null
      }
    var gifLoading by remember(safeMediaUrl, isVideoGif) {
      mutableStateOf(!isVideoGif && !isGifInMemCache && downloadedGifFile == null)
    }
    var gifNaturalRatio by remember(safeMediaUrl) { mutableFloatStateOf(0f) }
    val syncGifRatio =
      remember(safeMediaUrl, media.width, media.height) {
        MediaAspectRatioCache.resolveMemoryOnlyRatio(
          url = safeMediaUrl,
          media = media,
        )
      }
    val resolvedGifRatio =
      when {
        gifNaturalRatio > 0f -> gifNaturalRatio
        fetchedRatio > 0f -> fetchedRatio
        else -> syncGifRatio
      }
    val gifBoxSize =
      remember(resolvedGifRatio, forcedWidth, hasCaptionOrHeader) {
        if (forcedWidth != null) {
          val minR = if (hasCaptionOrHeader) 0.68f else 0.50f
          val r = (resolvedGifRatio?.takeIf { it.isFinite() && it > 0.05f } ?: (4f / 3f)).coerceIn(minR, 2.30f)
          MediaBoxSize(width = forcedWidth, height = (forcedWidth / r).coerceIn(112.dp, 320.dp))
        } else {
          computeTelegramMediaBoxSize(
            aspectRatio = resolvedGifRatio,
            maxWidth = 264.dp,
            maxHeight = 320.dp,
            minWidth = 148.dp,
            minHeight = 120.dp,
            defaultRatio = 4f / 3f,
            hasCaptionOrHeader = hasCaptionOrHeader,
          )
        }
      }
    val isLowRam = CardinalApplication.effectiveLowRam
    val activeInlineGifUrl: String? =
      if (!isDownloaded || !isLowRam) {
        null
      } else {
        val observed by ActiveInlineGifController.activeUrl.collectAsStateWithLifecycle()
        observed
      }
    // Prevent deadlock on low-RAM devices when autoPlayGifs is enabled and no GIF is currently active
    LaunchedEffect(downloadedGifFile?.absolutePath, downloadPrefs.autoPlayGifs, isLowRam, activeInlineGifUrl) {
      if (downloadedGifFile != null && downloadPrefs.autoPlayGifs && isLowRam && activeInlineGifUrl == null) {
        ActiveInlineGifController.activate(safeMediaUrl)
      }
    }
    val allowedByCoordinator = !isDownloaded || !isLowRam || activeInlineGifUrl == safeMediaUrl
    val shouldPlayInline =
      downloadedGifFile != null &&
        allowedByCoordinator &&
        (downloadPrefs.autoPlayGifs || userTappedToPlayGif)

    Box(
      modifier =
        modifier
          .size(width = gifBoxSize.width, height = gifBoxSize.height)
          .clip(RoundedCornerShape(14.dp))
          .background(Color(0xFF141B26))
          .clickable {
            when {
              isDownloading -> downloadManager.cancelDownload(safeMediaUrl)
              !isDownloaded -> startDownloadAndMaybeOpen(false)
              !shouldPlayInline -> {
                userTappedToPlayGif = true
                ActiveInlineGifController.activate(safeMediaUrl)
              }
              else -> showLightbox = true
            }
          }
          .testTag("gif_media_card"),
      contentAlignment = Alignment.Center,
    ) {
      when {
        // STATE 1: Not downloaded — NEVER auto-play or fetch over network!
        downloadedGifFile == null -> {
          BlurredMediaBackdrop(
            thumbDataUri = effectiveThumb,
            mediaUrl = safeMediaUrl,
            fallbackBrush =
              Brush.linearGradient(
                listOf(Color(0xFF182233), Color(0xFF233044), Color(0xFF141B26))
              ),
            scrimAlpha = 0.20f,
            modifier = Modifier.fillMaxSize(),
          )
          Column(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
          ) {
            Box(
              modifier =
                Modifier.size(54.dp)
                  .clip(CircleShape)
                  .background(Color(0xFFEC4899).copy(alpha = 0.30f)),
              contentAlignment = Alignment.Center,
            ) {
              if (isDownloading) {
                val pct = downloadingInfo?.progress
                if (pct != null && pct > 0f) {
                  CircularProgressIndicator(
                    progress = { pct.coerceIn(0f, 1f) },
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.24f),
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(34.dp),
                  )
                } else {
                  CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(34.dp),
                  )
                }
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = "لغو دانلود",
                  tint = Color.White,
                  modifier = Modifier.size(16.dp),
                )
              } else {
                Icon(
                  imageVector = Icons.Rounded.Download,
                  contentDescription = "دانلود گیف",
                  tint = Color.White,
                  modifier = Modifier.size(26.dp),
                )
              }
            }
            Spacer(Modifier.height(10.dp))
            Text(
              text =
                when {
                  isDownloading -> {
                    val pct = downloadingInfo?.progress?.let { "${(it * 100).toInt()}%" }
                    if (pct != null) "در حال دانلود گیف... $pct" else "در حال دانلود گیف..."
                  }
                  failedInfo != null -> "خطا در دانلود • تلاش مجدد"
                  else -> "دانلود گیف${sizeText?.let { " ($it)" } ?: ""}"
                },
              color = Color.White,
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
        // STATE 2: Downloaded, autoPlayGifs is OFF and user has not tapped to play yet
        !shouldPlayInline -> {
          Box(
            modifier = Modifier.fillMaxSize().background(Color(0xFF1A2230)),
            contentAlignment = Alignment.Center,
          ) {
            BlurredMediaBackdrop(
              thumbDataUri = effectiveThumb,
              mediaUrl = safeMediaUrl,
              scrimAlpha = 0.08f,
              modifier = Modifier.fillMaxSize(),
            )
            val gifPreviewDim = if (CardinalApplication.effectiveUltraLowEnd) 280 else 420
            val frameReq =
              remember(downloadedGifFile.absolutePath, isVideoGif, context, gifPreviewDim) {
                ImageRequest.Builder(context)
                  .data(downloadedGifFile)
                  .memoryCacheKey("${safeMediaUrl}_preview_0")
                  .apply {
                    if (isVideoGif) videoFrameMillis(0L) else repeatCount(0)
                    if (CardinalApplication.effectiveLowRam) bitmapConfig(Bitmap.Config.RGB_565)
                  }
                  .size(coil.size.Size(gifPreviewDim, gifPreviewDim))
                  .scale(coil.size.Scale.FILL)
                  .precision(Precision.AUTOMATIC)
                  .allowHardware(false)
                  .crossfade(false)
                  .build()
              }
            AsyncImage(
              model = frameReq,
              contentDescription = media.filename ?: "پیش‌نمایش گیف",
              contentScale = ContentScale.Crop,
              onState = { st ->
                if (st is AsyncImagePainter.State.Success) {
                  val sz = st.painter.intrinsicSize
                  if (sz != androidx.compose.ui.geometry.Size.Unspecified && sz.width > 0f && sz.height > 0f) {
                    val r = sz.width / sz.height
                    MediaAspectRatioCache.put(safeMediaUrl, r)
                    gifNaturalRatio = r
                  }
                }
              },
              modifier = Modifier.fillMaxSize(),
            )
            Surface(
              color = Color.Black.copy(alpha = 0.68f),
              shape = RoundedCornerShape(999.dp),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                Text(
                  text = "GIF",
                  color = Color.White,
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.Bold,
                )
                Icon(
                  imageVector = Icons.Rounded.PlayArrow,
                  contentDescription = "پخش گیف",
                  tint = Color.White,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }
        // STATE 3: Downloaded AND (autoPlayGifs || userTappedToPlayGif) — Play inline respecting scroll
        else -> {
          if (isVideoGif) {
            LaunchedEffect(safeMediaUrl, isLowRam) {
              if (!isLowRam || activeInlineGifUrl == null) {
                ActiveInlineGifController.activate(safeMediaUrl)
              }
            }
            DisposableEffect(safeMediaUrl) {
              onDispose { ActiveInlineGifController.deactivate(safeMediaUrl) }
            }
            LoopingGifVideoBox(
              sourceUrl = safeMediaUrl,
              localFile = downloadedGifFile,
              allowRemoteFetch = false,
              initialAspectRatio = resolvedGifRatio,
              thumbDataUri = effectiveThumb,
              fillContainerCrop = true,
              onVideoAspectResolved = { r ->
                MediaAspectRatioCache.put(safeMediaUrl, r)
                gifNaturalRatio = r
              },
              modifier = Modifier.fillMaxSize(),
              onError = { gifError = true },
            )
          } else {
            DisposableEffect(safeMediaUrl) {
              onDispose { ActiveInlineGifController.deactivate(safeMediaUrl) }
            }
            val scrollQuery = LocalIsChatScrolling.current
            val gifLifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
            var isChatScrolling by remember { mutableStateOf(scrollQuery()) }
            var isLifecycleResumed by remember {
              mutableStateOf(
                gifLifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
              )
            }
            var gifAnimatable by remember(downloadedGifFile.absolutePath, retryKey) {
              mutableStateOf<android.graphics.drawable.Animatable?>(null)
            }
            DisposableEffect(gifLifecycleOwner) {
              val obs = LifecycleEventObserver { _, event ->
                when (event) {
                  Lifecycle.Event.ON_RESUME -> isLifecycleResumed = true
                  Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isLifecycleResumed = false
                  else -> Unit
                }
              }
              gifLifecycleOwner.lifecycle.addObserver(obs)
              onDispose { gifLifecycleOwner.lifecycle.removeObserver(obs) }
            }
            DisposableEffect(gifAnimatable) {
              onDispose {
                val anim = gifAnimatable
                if (anim != null && anim.isRunning) {
                  runCatching { anim.stop() }
                }
              }
            }
            LaunchedEffect(scrollQuery) {
              snapshotFlow { scrollQuery() }
                .distinctUntilChanged()
                .collect { isChatScrolling = it }
            }
            LaunchedEffect(isChatScrolling, isLifecycleResumed, gifAnimatable) {
              val anim = gifAnimatable ?: return@LaunchedEffect
              if (isChatScrolling || !isLifecycleResumed) {
                if (anim.isRunning) runCatching { anim.stop() }
              } else if (!anim.isRunning) {
                runCatching { anim.start() }
              }
            }
            BlurredMediaBackdrop(
              thumbDataUri = effectiveThumb,
              mediaUrl = safeMediaUrl,
              scrimAlpha = 0.06f,
              modifier = Modifier.fillMaxSize(),
            )
            val gifReq =
              remember(downloadedGifFile.absolutePath, stableGifCacheKey, retryKey, context) {
                ImageRequest.Builder(context)
                  .data(downloadedGifFile)
                  .memoryCacheKey(stableGifCacheKey)
                  .allowHardware(false)
                  .repeatCount(-1)
                  .size(coil.size.Size(480, 480))
                  .scale(coil.size.Scale.FILL)
                  .precision(Precision.AUTOMATIC)
                  .crossfade(false)
                  .setParameter("retry_key", retryKey)
                  .build()
              }
            AsyncImage(
              model = gifReq,
              contentDescription = media.filename ?: "گیف",
              contentScale = ContentScale.Crop,
              onState = { st ->
                if (st is AsyncImagePainter.State.Success) {
                  gifLoading = false
                  gifError = false
                  val sz = st.painter.intrinsicSize
                  if (sz != androidx.compose.ui.geometry.Size.Unspecified && sz.width > 0f && sz.height > 0f) {
                    val r = sz.width / sz.height
                    MediaAspectRatioCache.put(safeMediaUrl, r)
                    gifNaturalRatio = r
                  }
                  val anim = st.result.drawable as? android.graphics.drawable.Animatable
                  gifAnimatable = anim
                  if (anim != null) {
                    if (isChatScrolling) anim.stop() else anim.start()
                  }
                } else if (st is AsyncImagePainter.State.Error) {
                  gifLoading = false
                  gifError = true
                }
              },
              modifier = Modifier.fillMaxSize(),
            )
          }

          if (gifError) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.padding(12.dp),
            ) {
              Icon(
                imageVector = Icons.Default.BrokenImage,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.78f),
                modifier = Modifier.size(28.dp),
              )
              FilledTonalButton(
                onClick = {
                  gifError = false
                  retryKey++
                },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
              ) {
                Text("تلاش مجدد", style = MaterialTheme.typography.labelSmall)
              }
            }
          }
        }
      }

      // Permanent GIF badge
      Surface(
        color = Color.Black.copy(alpha = 0.62f),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
      ) {
        val durLabel = media.durationSec?.takeIf { it > 0 }?.let { "${it}s" }
        Text(
          text = listOfNotNull("GIF", durLabel, sizeText).joinToString(" • "),
          color = Color.White,
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        )
      }

      // Compact Save-to-GIFs star button
      Surface(
        onClick = {
          app.gifRepository.saveGifAndSync(
            repo = app.repository,
            item =
              GifItem(
                id = 0L,
                url = safeMediaUrl,
                filename = media.filename.orEmpty(),
                format = media.format.orEmpty().ifBlank { if (isVideoGif) "mp4" else "gif" },
                mime = media.mime.orEmpty().ifBlank { if (isVideoGif) "video/mp4" else "image/gif" },
                sizeBytes = media.sizeBytes ?: 0L,
                durationSec = media.durationSec ?: 0,
                isVideo = isVideoGif,
                thumb = effectiveThumb,
                width = media.width,
                height = media.height,
              ),
            scope = scope,
          )
          Toast.makeText(
            context,
            "در گیف‌های شما ذخیره شد ⭐ (ارسال مجدد بدون مصرف حجم)",
            Toast.LENGTH_SHORT,
          ).show()
        },
        color = Color.Black.copy(alpha = 0.62f),
        shape = CircleShape,
        modifier =
          Modifier.align(Alignment.TopEnd)
            .padding(4.dp)
            .minimumInteractiveComponentSize()
            .size(32.dp)
            .testTag("gif_card_save_star"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = if (isGifSaved) Icons.Rounded.Star else Icons.Default.StarOutline,
            contentDescription = if (isGifSaved) "ذخیره‌شده در گیف‌ها" else "ذخیره در گیف‌های من",
            tint = if (isGifSaved) Color(0xFFFACC15) else Color.White,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  } else if (isImage) {
    val mediaDataMaxDim =
      when {
        CardinalApplication.effectiveUltraLowEnd -> 360
        CardinalApplication.effectiveLowRam -> 512
        else -> 768
      }
    val dataBitmap = rememberDataUriImageBitmap(safeMediaUrl, maxDim = mediaDataMaxDim)
    val density = LocalDensity.current
    var naturalRatio by remember(safeMediaUrl) { mutableFloatStateOf(0f) }
    val syncImgRatio =
      remember(safeMediaUrl, media.width, media.height) {
        MediaAspectRatioCache.resolveMemoryOnlyRatio(
          url = safeMediaUrl,
          media = media,
        )
      }
    val resolvedRatio =
      remember(dataBitmap, naturalRatio, fetchedRatio, syncImgRatio) {
        when {
          dataBitmap != null && dataBitmap.height > 0 ->
            dataBitmap.width.toFloat() / dataBitmap.height.toFloat()
          naturalRatio > 0f -> naturalRatio
          fetchedRatio > 0f -> fetchedRatio
          syncImgRatio != null -> syncImgRatio
          else -> null
        }
      }
    val imgBoxSize =
      remember(resolvedRatio, forcedWidth, hasCaptionOrHeader) {
        if (forcedWidth != null) {
          val minR = if (hasCaptionOrHeader) 0.68f else 0.50f
          val r = (resolvedRatio?.takeIf { it.isFinite() && it > 0.05f } ?: (4f / 3f)).coerceIn(minR, 2.30f)
          MediaBoxSize(width = forcedWidth, height = (forcedWidth / r).coerceIn(112.dp, 320.dp))
        } else {
          computeTelegramMediaBoxSize(
            aspectRatio = resolvedRatio,
            maxWidth = 264.dp,
            maxHeight = 320.dp,
            minWidth = 144.dp,
            minHeight = 112.dp,
            defaultRatio = 4f / 3f,
            hasCaptionOrHeader = hasCaptionOrHeader,
          )
        }
      }
    if (isRevealed) {
      var imgError by remember(safeMediaUrl) { mutableStateOf(false) }
      var retryKey by remember(safeMediaUrl) { mutableIntStateOf(0) }
      val isUltraLiteImg = CardinalApplication.effectiveUltraLowEnd
      val isLowRamImg = CardinalApplication.effectiveLowRam
      val mediaCapPx =
        when {
          isUltraLiteImg -> 360
          isLowRamImg -> 540
          else -> 720
        }
      val targetWidthDp = forcedWidth ?: 264.dp
      val maxWpx = remember(density, mediaCapPx, targetWidthDp) { with(density) { targetWidthDp.roundToPx() }.coerceIn(240, mediaCapPx) }
      val maxHpx = remember(density, mediaCapPx) { with(density) { 320.dp.roundToPx() }.coerceIn(240, mediaCapPx) }
      val stableCacheKey = remember(safeMediaUrl, maxWpx, maxHpx) { "media_img_${safeMediaUrl}_${maxWpx}x${maxHpx}" }
      val isInMemoryCache =
        remember(stableCacheKey, context) {
          Coil.imageLoader(context).memoryCache?.get(MemoryCache.Key(stableCacheKey)) != null
        }
      var imgLoading by remember(safeMediaUrl) { mutableStateOf(!isInMemoryCache && localFile == null) }

      Box(
        modifier =
          modifier
            .size(width = imgBoxSize.width, height = imgBoxSize.height)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF141B26))
            .clickable { if (localFile != null || dataBitmap != null || !imgError) showLightbox = true },
        contentAlignment = Alignment.Center,
      ) {
        if (dataBitmap != null) {
          Image(
            bitmap = dataBitmap,
            contentDescription = media.filename ?: "تصویر",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          if (imgLoading || imgError) {
            BlurredMediaBackdrop(
              thumbDataUri = effectiveThumb,
              mediaUrl = safeMediaUrl,
              scrimAlpha = 0.0f,
              modifier = Modifier.fillMaxSize(),
            )
          }
          val modelData: Any = localFile ?: safeMediaUrl
          val skipFade = localFile != null || isInMemoryCache || isLowRamImg
          val mediaReq =
            remember(modelData, stableCacheKey, retryKey, context, maxWpx, maxHpx, isLowRamImg, skipFade) {
              ImageRequest.Builder(context)
                .data(modelData)
                .memoryCacheKey(stableCacheKey)
                .size(coil.size.Size(maxWpx, maxHpx))
                .scale(coil.size.Scale.FILL)
                .precision(Precision.AUTOMATIC)
                .apply {
                  if (isLowRamImg) {
                    bitmapConfig(android.graphics.Bitmap.Config.RGB_565)
                  }
                  if (skipFade) {
                    crossfade(false)
                  } else {
                    crossfade(100)
                  }
                }
                .setParameter("retry_key", retryKey)
                .build()
            }
          AsyncImage(
            model = mediaReq,
            contentDescription = media.filename ?: "تصویر",
            contentScale = ContentScale.Crop,
            onState = { st ->
              when (st) {
                is AsyncImagePainter.State.Success -> {
                  imgLoading = false
                  imgError = false
                  val sz = st.painter.intrinsicSize
                  if (sz != androidx.compose.ui.geometry.Size.Unspecified && sz.width > 0f && sz.height > 0f) {
                    val r = sz.width / sz.height
                    MediaAspectRatioCache.put(safeMediaUrl, r)
                    naturalRatio = r
                  }
                }
                is AsyncImagePainter.State.Error -> {
                  imgLoading = false
                  imgError = true
                  Log.w("CardinalMedia", "Failed to load media ($safeMediaUrl): ${st.result.throwable.message}")
                }
                is AsyncImagePainter.State.Loading -> {
                  if (localFile == null && !isInMemoryCache) {
                    imgLoading = true
                  }
                }
                else -> Unit
              }
            },
            modifier = Modifier.fillMaxSize(),
          )
        }

        if (dataBitmap == null && localFile == null && imgLoading) {
          CircularProgressIndicator(strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
        } else if (dataBitmap == null && imgError) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(16.dp),
          ) {
            Icon(
              imageVector = Icons.Default.BrokenImage,
              contentDescription = "خطا در بارگذاری تصویر",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(32.dp),
            )
            Text(
              text = "بارگذاری تصویر ناموفق بود",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilledTonalButton(
                onClick = { retryKey++ },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.heightIn(min = 36.dp),
              ) {
                Text("تلاش مجدد", style = MaterialTheme.typography.labelSmall)
              }
              OutlinedButton(
                onClick = { startDownloadAndMaybeOpen(false) },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.heightIn(min = 36.dp),
              ) {
                Text("دانلود", style = MaterialTheme.typography.labelSmall)
              }
            }
          }
        }
        Row(
          modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (downloadedRecord != null) {
            Surface(
              color = Color(0xFF10B981).copy(alpha = 0.88f),
              shape = RoundedCornerShape(8.dp),
            ) {
              Text(
                text = "دانلودشده",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
              )
            }
          }
          Surface(
            color = Color.Black.copy(alpha = 0.62f),
            shape = RoundedCornerShape(8.dp),
          ) {
            Text(
              text = media.format?.uppercase() ?: "IMG",
              color = Color.White,
              style = MaterialTheme.typography.labelSmall,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            )
          }
          Surface(
            onClick = { showLightbox = true },
            color = Color.Black.copy(alpha = 0.62f),
            shape = CircleShape,
            modifier = Modifier.size(32.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Default.Fullscreen,
                contentDescription = "نمایش تمام‌صفحه",
                tint = Color.White,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }
    } else {
      // Telegram-style inline blurred photo preview with centered download circle + progress ring
      val sizeLabel = Formatters.formatBytes(media.sizeBytes).ifBlank { null }
      val extLabel = media.format?.uppercase()?.takeIf { it.isNotBlank() } ?: "IMG"
      Box(
        modifier =
          modifier
            .size(width = imgBoxSize.width, height = imgBoxSize.height)
            .clip(RoundedCornerShape(14.dp))
            .clickable {
              if (isDownloading) downloadManager.cancelDownload(safeMediaUrl)
              else startDownloadAndMaybeOpen(false)
            },
        contentAlignment = Alignment.Center,
      ) {
        BlurredMediaBackdrop(
          thumbDataUri = effectiveThumb,
          mediaUrl = safeMediaUrl,
          fallbackBrush =
            Brush.linearGradient(
              listOf(Color(0xFF1B2638), Color(0xFF283A52), Color(0xFF16202F))
            ),
          scrimAlpha = 0.22f,
          modifier = Modifier.fillMaxSize(),
        )
        Surface(
          color = Color.Black.copy(alpha = 0.56f),
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
        ) {
          Text(
            text = if (sizeLabel != null) "$extLabel • $sizeLabel" else extLabel,
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
          )
        }
        Box(
          modifier =
            Modifier.size(52.dp)
              .clip(CircleShape)
              .background(Color.Black.copy(alpha = 0.58f)),
          contentAlignment = Alignment.Center,
        ) {
          if (isDownloading) {
            val prog = downloadingInfo?.progress ?: 0f
            if (prog > 0.02f) {
              CircularProgressIndicator(
                progress = { prog },
                color = Color.White,
                strokeWidth = 2.6.dp,
                modifier = Modifier.size(44.dp),
              )
            } else {
              CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.6.dp,
                modifier = Modifier.size(44.dp),
              )
            }
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = "لغو دانلود",
              tint = Color.White,
              modifier = Modifier.size(20.dp),
            )
          } else {
            Icon(
              imageVector = Icons.Rounded.Download,
              contentDescription = "دانلود تصویر",
              tint = Color.White,
              modifier = Modifier.size(26.dp),
            )
          }
        }
        if (failedInfo != null) {
          Text(
            text = "خطا • تلاش مجدد",
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFFFFB4AB),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
          )
        } else if (isDownloading && downloadingInfo != null) {
          val pct = (downloadingInfo.progress * 100f).toInt()
          Text(
            text = "${Formatters.formatInt(pct)}٪",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
          )
        }
      }
    }
  } else if (isVideo) {
    // Telegram-style inline video preview frame with blurred micro-thumb & exact aspect ratio
    val sizeLabel = Formatters.formatBytes(media.sizeBytes).ifBlank { null }
    val extLabel = media.format?.uppercase()?.takeIf { it.isNotBlank() } ?: "MP4"
    val ultraLiteVideo = CardinalApplication.effectiveUltraLowEnd
    val lowRamVideo = CardinalApplication.effectiveLowRam
    val skipRemoteVideoThumb =
      localFile == null &&
        (lowRamVideo || !NetworkPolicyHelper.shouldAutoDownloadImage(downloadPrefs, networkType, media.sizeBytes))
    var videoNaturalRatio by remember(safeMediaUrl) { mutableFloatStateOf(0f) }
    val syncVideoRatio =
      remember(safeMediaUrl, media.width, media.height) {
        MediaAspectRatioCache.resolveMemoryOnlyRatio(
          url = safeMediaUrl,
          media = media,
        )
      }
    val resolvedVideoRatio =
      when {
        videoNaturalRatio > 0f -> videoNaturalRatio
        fetchedRatio > 0f -> fetchedRatio
        else -> syncVideoRatio
      }
    val videoBoxSize =
      remember(resolvedVideoRatio, forcedWidth, hasCaptionOrHeader) {
        if (forcedWidth != null) {
          val minR = if (hasCaptionOrHeader) 0.68f else 0.50f
          val r = (resolvedVideoRatio?.takeIf { it.isFinite() && it > 0.05f } ?: (4f / 3f)).coerceIn(minR, 2.30f)
          MediaBoxSize(width = forcedWidth, height = (forcedWidth / r).coerceIn(112.dp, 320.dp))
        } else {
          computeTelegramMediaBoxSize(
            aspectRatio = resolvedVideoRatio,
            maxWidth = 264.dp,
            maxHeight = 320.dp,
            minWidth = 148.dp,
            minHeight = 112.dp,
            defaultRatio = 4f / 3f,
            hasCaptionOrHeader = hasCaptionOrHeader,
          )
        }
      }
    val thumbData: Any = localFile ?: safeMediaUrl
    val thumbReq =
      remember(thumbData, safeMediaUrl, context, skipRemoteVideoThumb, ultraLiteVideo, lowRamVideo) {
        if (skipRemoteVideoThumb) null
        else {
          val thumbW =
            when {
              ultraLiteVideo -> 320
              lowRamVideo -> 420
              else -> 560
            }
          val thumbH =
            when {
              ultraLiteVideo -> 240
              lowRamVideo -> 320
              else -> 420
            }
          ImageRequest.Builder(context)
            .data(thumbData)
            .memoryCacheKey("video_thumb_${safeMediaUrl}_${thumbW}x${thumbH}")
            .videoFrameMillis(800L)
            .size(coil.size.Size(thumbW, thumbH))
            .scale(coil.size.Scale.FILL)
            .precision(Precision.AUTOMATIC)
            .bitmapConfig(if (lowRamVideo) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888)
            .crossfade(false)
            .build()
        }
      }
    var thumbFailed by remember(thumbData) { mutableStateOf(false) }

    Box(
      modifier =
        modifier
          .size(width = videoBoxSize.width, height = videoBoxSize.height)
          .clip(RoundedCornerShape(14.dp))
          .clickable {
            val validLocal = localFile?.takeIf { it.exists() && it.length() > 1024L }
            if (downloadedRecord != null && validLocal == null) {
              scope.launch { downloadManager.deleteRecord(downloadedRecord.id) }
            }
            showVideoPlayer = true
          },
      contentAlignment = Alignment.Center,
    ) {
      BlurredMediaBackdrop(
        thumbDataUri = effectiveThumb,
        mediaUrl = safeMediaUrl,
        fallbackBrush =
          if (ultraLiteVideo) {
            SolidColor(Color(0xFF1A2230))
          } else {
            Brush.linearGradient(
              listOf(Color(0xFF141B29), Color(0xFF233044), Color(0xFF111827))
            )
          },
        scrimAlpha = if (skipRemoteVideoThumb || thumbFailed) 0.22f else 0.08f,
        modifier = Modifier.fillMaxSize(),
      )
      if (!skipRemoteVideoThumb && thumbReq != null && !thumbFailed) {
        AsyncImage(
          model = thumbReq,
          contentDescription = media.filename ?: "ویدیو",
          contentScale = ContentScale.Crop,
          onState = { st ->
            when (st) {
              is AsyncImagePainter.State.Success -> {
                val sz = st.painter.intrinsicSize
                if (sz != androidx.compose.ui.geometry.Size.Unspecified && sz.width > 0f && sz.height > 0f) {
                  val r = sz.width / sz.height
                  MediaAspectRatioCache.put(safeMediaUrl, r)
                  videoNaturalRatio = r
                }
              }
              is AsyncImagePainter.State.Error -> thumbFailed = true
              else -> Unit
            }
          },
          modifier = Modifier.fillMaxSize(),
        )
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(Color.Black.copy(alpha = 0.24f))
        )
      }

      Surface(
        color = Color.Black.copy(alpha = 0.62f),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Videocam,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(13.dp),
          )
          Text(
            text = if (sizeLabel != null) "$extLabel • $sizeLabel" else extLabel,
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
          )
        }
      }

      if (isDownloading) {
        val prog = downloadingInfo?.progress ?: 0f
        Row(
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              Modifier.size(52.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.68f))
                .clickable { showVideoPlayer = true }
                .testTag("video_card_play_during_download_btn"),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.PlayArrow,
              contentDescription = "پخش آنلاین ویدیو",
              tint = Color.White,
              modifier = Modifier.size(30.dp),
            )
          }
          Box(
            modifier =
              Modifier.size(52.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.68f))
                .clickable { downloadManager.cancelDownload(safeMediaUrl) }
                .testTag("video_card_cancel_download_btn"),
            contentAlignment = Alignment.Center,
          ) {
            if (prog > 0.02f) {
              CircularProgressIndicator(
                progress = { prog },
                color = Color.White,
                strokeWidth = 2.8.dp,
                modifier = Modifier.size(46.dp),
              )
            } else {
              CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.8.dp,
                modifier = Modifier.size(46.dp),
              )
            }
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = "توقف دانلود",
              tint = Color.White,
              modifier = Modifier.size(22.dp),
            )
          }
        }
      } else {
        Box(
          modifier =
            Modifier.size(56.dp)
              .clip(CircleShape)
              .background(Color.Black.copy(alpha = 0.62f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = if (localFile != null) "پخش ویدیو" else "پخش آنلاین ویدیو",
            tint = Color.White,
            modifier = Modifier.size(32.dp),
          )
        }
      }

      if (canOpenWebView || (localFile == null && !isDownloading)) {
        Row(
          modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (canOpenWebView) {
            Box(
              modifier =
                Modifier.minimumInteractiveComponentSize()
                  .size(32.dp)
                  .clip(CircleShape)
                  .background(Color.Black.copy(alpha = 0.62f))
                  .clickable { openEyeMode() }
                  .testTag("video_card_webview_btn"),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Rounded.OpenInBrowser,
                contentDescription = "باز کردن در مرورگر",
                tint = Color.White,
                modifier = Modifier.size(18.dp),
              )
            }
          }
          if (localFile == null && !isDownloading) {
            Box(
              modifier =
                Modifier.minimumInteractiveComponentSize()
                  .size(32.dp)
                  .clip(CircleShape)
                  .background(Color.Black.copy(alpha = 0.62f))
                  .clickable { startDownloadAndMaybeOpen(false) }
                  .testTag("video_card_download_btn"),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = "دانلود ویدیو",
                tint = Color.White,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }

      if (failedInfo != null) {
        Text(
          text = "خطا • تلاش مجدد",
          style = MaterialTheme.typography.labelSmall,
          color = Color(0xFFFFB4AB),
          modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
        )
      } else if (isDownloading && downloadingInfo != null) {
        val pct = (downloadingInfo.progress * 100f).toInt()
        Text(
          text = "${Formatters.formatInt(pct)}٪",
          style = MaterialTheme.typography.labelSmall,
          color = Color.White,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
        )
      }
    }
  } else {
    val containerBg =
      if (isInOutgoingBubble) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
      else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    val contentTint = textColor
    val subTint = metaColor

    Surface(
      shape = RoundedCornerShape(12.dp),
      color = containerBg,
      border =
        BorderStroke(
          0.6.dp,
          if (isInOutgoingBubble) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
          else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
        ),
      modifier =
        modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .clickable {
            when {
              isDownloading -> downloadManager.cancelDownload(safeMediaUrl)
              downloadedRecord != null -> {
                downloadManager.openDownloadedFile(context, downloadedRecord)
              }
              else -> startDownloadAndMaybeOpen(false)
            }
          },
    ) {
      Row(
        modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Box(
          modifier =
            Modifier.size(44.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(
                if (downloadedRecord != null) Color(0xFF10B981).copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
              ),
          contentAlignment = Alignment.Center,
        ) {
          if (isDownloading) {
            val prog = downloadingInfo?.progress ?: 0f
            if (prog > 0.02f) {
              CircularProgressIndicator(
                progress = { prog },
                strokeWidth = 2.5.dp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp),
              )
            } else {
              CircularProgressIndicator(
                strokeWidth = 2.5.dp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
              )
            }
            Icon(
              imageVector = Icons.Default.Close,
              contentDescription = "لغو دانلود",
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(16.dp),
            )
          } else {
            Icon(
              imageVector =
                if (downloadedRecord != null) Icons.AutoMirrored.Filled.InsertDriveFile
                else Icons.Rounded.Download,
              contentDescription = null,
              tint =
                when {
                  downloadedRecord != null -> Color(0xFF10B981)
                  isInOutgoingBubble -> textColor
                  else -> MaterialTheme.colorScheme.primary
                },
              modifier = Modifier.size(22.dp),
            )
          }
        }
        Column(modifier = Modifier.weight(1f)) {
          val displayTitle =
            remember(media.filename, safeMediaUrl) {
              val rawName = media.filename?.trim().orEmpty()
              val baseName = rawName.substringBeforeLast('.').lowercase()
              val genericNames =
                setOf("", "file", "download", "dl", "view", "get", "open", "uc", "index", "index.php", "attachment")
              val isGeneric = rawName.isBlank() || baseName in genericNames || rawName.lowercase() in genericNames
              if (!isGeneric) {
                rawName
              } else {
                val parsedUri = runCatching { Uri.parse(safeMediaUrl) }.getOrNull()
                val queryFile =
                  listOf("filename", "file", "name", "download")
                    .firstNotNullOfOrNull { key ->
                      parsedUri?.getQueryParameter(key)?.trim()?.takeIf { it.isNotBlank() }
                    }
                val host = parsedUri?.host?.removePrefix("www.")?.takeIf { it.isNotBlank() }
                when {
                  queryFile != null -> queryFile
                  host != null -> "فایل پیوست (${Formatters.ltrIsolate(host)})"
                  else -> "فایل پیوست"
                }
              }
            }
          Text(
            text = displayTitle,
            style = MaterialTheme.typography.titleSmall,
            color = contentTint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(modifier = Modifier.height(2.dp))
          val metaLine =
            when {
              isDownloading && downloadingInfo != null -> {
                val pct = (downloadingInfo.progress * 100f).toInt()
                val readStr = Formatters.formatBytes(downloadingInfo.bytesRead)
                val totalStr =
                  if (downloadingInfo.totalBytes > 0L) Formatters.formatBytes(downloadingInfo.totalBytes)
                  else ""
                if (totalStr.isNotEmpty()) "${Formatters.formatInt(pct)}٪ • $readStr / $totalStr • لغو"
                else "در حال دانلود... $readStr • لغو"
              }
              failedInfo != null -> "${failedInfo.message} • تلاش مجدد"
              downloadedRecord != null -> {
                listOfNotNull(
                  "دانلودشده",
                  media.format?.uppercase()?.takeIf { it.isNotBlank() },
                  Formatters.formatBytes(downloadedRecord.sizeBytes).ifBlank { null },
                ).joinToString(" • ")
              }
              else -> {
                listOfNotNull(
                  media.format?.uppercase()?.takeIf { it.isNotBlank() },
                  Formatters.formatBytes(media.sizeBytes).ifBlank { null },
                  "دانلود درون‌برنامه‌ای",
                ).joinToString(" • ")
              }
            }
          Text(
            text = metaLine,
            style = MaterialTheme.typography.labelSmall,
            color =
              when {
                failedInfo != null -> MaterialTheme.colorScheme.error
                downloadedRecord != null -> Color(0xFF10B981)
                else -> subTint
              },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (canOpenWebView) {
          IconButton(
            onClick = { openEyeMode() },
            modifier = Modifier.testTag("file_card_webview_btn"),
          ) {
            Icon(
              imageVector = Icons.Rounded.OpenInBrowser,
              contentDescription = "باز کردن در مرورگر",
              tint = subTint,
              modifier = Modifier.size(19.dp),
            )
          }
        }
        if (downloadedRecord != null) {
          IconButton(
            onClick = {
              scope.launch {
                val res = downloadManager.exportToPublicDeviceStorage(context, downloadedRecord)
                Toast.makeText(context, res.getOrElse { it.message ?: "ذخیره ناموفق بود." }, Toast.LENGTH_SHORT).show()
              }
            }
          ) {
            Icon(
              imageVector = Icons.Rounded.SaveAlt,
              contentDescription = "ذخیره در گوشی",
              tint = subTint,
              modifier = Modifier.size(18.dp),
            )
          }
          IconButton(onClick = { downloadManager.shareDownloadedFile(context, downloadedRecord) }) {
            Icon(
              imageVector = Icons.Rounded.Share,
              contentDescription = "اشتراک‌گذاری",
              tint = subTint,
              modifier = Modifier.size(18.dp),
            )
          }
        } else {
          IconButton(
            onClick = {
              clipboard.setText(AnnotatedString(safeMediaUrl))
              Toast.makeText(context, "لینک رسانه کپی شد.", Toast.LENGTH_SHORT).show()
            }
          ) {
            Icon(
              imageVector = Icons.Default.ContentCopy,
              contentDescription = "کپی لینک رسانه",
              tint = subTint,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }
  }

  if (showVideoPlayer) {
    val activeRec = downloadedRecord
    val validLocalFile =
      remember(localFile) {
        localFile?.takeIf { it.exists() && it.length() > 1024L }
      }
    CardinalVideoPlayerDialog(
      localFile = validLocalFile,
      streamUrl = safeMediaUrl,
      title = media.filename ?: "ویدیو",
      downloadState = taskState ?: DownloadState.Idle,
      isDownloaded = validLocalFile != null,
      onStartDownload = { startDownloadAndMaybeOpen(false) },
      onCancelDownload = { downloadManager.cancelDownload(safeMediaUrl) },
      onDismiss = { showVideoPlayer = false },
      onSaveToGallery =
        activeRec?.takeIf { validLocalFile != null }?.let { rec ->
          {
            scope.launch {
              val res = downloadManager.exportToPublicDeviceStorage(context, rec)
              Toast.makeText(context, res.getOrElse { it.message ?: "ذخیره ویدیو ناموفق بود." }, Toast.LENGTH_SHORT).show()
            }
          }
        },
      onOpenExternal = {
        if (activeRec != null && validLocalFile != null) {
          downloadManager.openDownloadedFile(context, activeRec)
        } else if (canOpenWebView) {
          runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safeMediaUrl))) }
        }
      },
      onOpenWebView =
        if (canOpenWebView) {
          {
            showVideoPlayer = false
            openEyeMode()
          }
        } else null,
    )
  }

  if (showWebView) {
    CardinalMediaWebViewDialog(
      url = safeMediaUrl,
      title = media.filename ?: if (isVideo) "پخش ویدیو" else "مشاهده فایل",
      onDismiss = { showWebView = false },
      onStartDownload =
        if (localFile == null && !isDownloading) {
          { startDownloadAndMaybeOpen(false) }
        } else null,
    )
  }

  if (showLightbox) {
    val activeRec = downloadedRecord
    val isVideoGifForLightbox =
      isGif &&
        (media.type.equals("video", ignoreCase = true) ||
          media.mime?.lowercase()?.startsWith("video/") == true)
    val cachedForLightbox =
      remember(safeMediaUrl, localFile, context) {
        localFile ?: if (isVideoGifForLightbox) GifStreamCache.peekCachedGifFile(context, safeMediaUrl) else null
      }
    MediaLightboxDialog(
      url = safeMediaUrl,
      localFilePath = activeRec?.localPath,
      localFile = cachedForLightbox,
      title = media.filename ?: if (isGif) "گیف" else "تصویر",
      isGif = isGif,
      isVideoGif = isVideoGifForLightbox,
      onSaveGif =
        if (isGif) {
          {
            app.gifRepository.saveGifAndSync(
              repo = app.repository,
              item =
                GifItem(
                  id = 0L,
                  url = safeMediaUrl,
                  filename = media.filename.orEmpty(),
                  format = media.format.orEmpty().ifBlank { if (isVideoGifForLightbox) "mp4" else "gif" },
                  mime = media.mime.orEmpty().ifBlank { if (isVideoGifForLightbox) "video/mp4" else "image/gif" },
                  sizeBytes = media.sizeBytes ?: 0L,
                  durationSec = media.durationSec ?: 0,
                  isVideo = isVideoGifForLightbox,
                  thumb = effectiveThumb,
                  width = media.width,
                  height = media.height,
                ),
              scope = scope,
            )
            Toast.makeText(
              context,
              "در گیف‌های شما ذخیره شد ⭐ (ارسال مجدد بدون مصرف حجم)",
              Toast.LENGTH_SHORT,
            ).show()
          }
        } else null,
      onDismiss = { showLightbox = false },
      onCopyLink = {
        clipboard.setText(AnnotatedString(safeMediaUrl))
        Toast.makeText(context, "لینک تصویر کپی شد.", Toast.LENGTH_SHORT).show()
      },
      onOpenExternal = {
        if (activeRec != null) {
          downloadManager.openDownloadedFile(context, activeRec)
        } else {
          scope.launch {
            val res =
              downloadManager.download(
                url = safeMediaUrl,
                suggestedFileName = media.filename,
                mimeType = media.mime,
                category = DownloadCategory.IMAGE,
                chatTitle = chatTitle,
              )
            if (res is DownloadState.Completed) {
              Toast.makeText(context, "تصویر در حافظه برنامه ذخیره شد.", Toast.LENGTH_SHORT).show()
            } else if (res is DownloadState.Failed) {
              Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
            }
          }
        }
      },
      onSaveToGallery = {
        scope.launch {
          val rec =
            activeRec
              ?: (downloadManager.download(
                url = safeMediaUrl,
                suggestedFileName = media.filename,
                mimeType = media.mime,
                category = DownloadCategory.IMAGE,
                chatTitle = chatTitle,
              ) as? DownloadState.Completed)?.record
          if (rec != null) {
            val res = downloadManager.exportToPublicDeviceStorage(context, rec)
            Toast.makeText(context, res.getOrElse { it.message ?: "ذخیره تصویر ناموفق بود." }, Toast.LENGTH_SHORT).show()
          } else {
            Toast.makeText(context, "ابتدا تصویر را دانلود کنید.", Toast.LENGTH_SHORT).show()
          }
        }
      },
      onShare =
        activeRec?.let { rec ->
          { downloadManager.shareDownloadedFile(context, rec) }
        },
    )
  }
}

private fun applyTextureViewCenterCrop(
  textureView: TextureView,
  videoWidth: Int,
  videoHeight: Int,
) {
  val viewW = textureView.width.toFloat()
  val viewH = textureView.height.toFloat()
  if (viewW <= 0f || viewH <= 0f || videoWidth <= 0 || videoHeight <= 0) return
  val scaleX: Float
  val scaleY: Float
  val videoRatio = videoWidth.toFloat() / videoHeight.toFloat()
  val viewRatio = viewW / viewH
  if (videoRatio > viewRatio) {
    scaleX = videoRatio / viewRatio
    scaleY = 1f
  } else {
    scaleX = 1f
    scaleY = viewRatio / videoRatio
  }
  val matrix = Matrix()
  matrix.setScale(scaleX, scaleY, viewW / 2f, viewH / 2f)
  textureView.setTransform(matrix)
}

@Composable
fun BlurredMediaBackdrop(
  thumbDataUri: String?,
  mediaUrl: String? = null,
  fallbackBrush: Brush =
    Brush.linearGradient(listOf(Color(0xFF1B2638), Color(0xFF283A52), Color(0xFF16202F))),
  scrimAlpha: Float = 0.22f,
  modifier: Modifier = Modifier,
) {
  if (!thumbDataUri.isNullOrBlank() && !mediaUrl.isNullOrBlank()) {
    remember(mediaUrl, thumbDataUri) {
      BlurredThumbBitmapCache.putRawThumb(mediaUrl, thumbDataUri)
      true
    }
  }
  val blurredBitmap =
    remember(thumbDataUri, mediaUrl) {
      BlurredThumbBitmapCache.getOrDecodeBlurred(
        thumbDataUri = thumbDataUri,
        fallbackUrl = mediaUrl,
      )
    }
  Box(modifier = modifier.background(fallbackBrush)) {
    if (blurredBitmap != null) {
      Image(
        bitmap = blurredBitmap,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        filterQuality = FilterQuality.High,
        modifier = Modifier.fillMaxSize(),
      )
      if (scrimAlpha > 0f) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = scrimAlpha)))
      }
    }
  }
}

@Composable
fun LoopingGifVideoBox(
  sourceUrl: String,
  localFile: File? = null,
  modifier: Modifier = Modifier,
  allowRemoteFetch: Boolean = true,
  initialAspectRatio: Float? = null,
  thumbDataUri: String? = null,
  fillContainerCrop: Boolean = false,
  onVideoAspectResolved: ((Float) -> Unit)? = null,
  onError: () -> Unit = {},
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val scrollQuery = LocalIsChatScrolling.current
  var isChatScrolling by remember { mutableStateOf(scrollQuery()) }
  var wasScrolling by remember { mutableStateOf(isChatScrolling) }
  LaunchedEffect(scrollQuery) {
    snapshotFlow { scrollQuery() }
      .distinctUntilChanged()
      .collect { isChatScrolling = it }
  }
  var resolvedFile by remember(sourceUrl, localFile) {
    mutableStateOf(
      localFile ?: if (allowRemoteFetch) GifStreamCache.peekCachedGifFile(context, sourceUrl) else null
    )
  }
  var loadFailed by remember(sourceUrl) { mutableStateOf(false) }
  var videoAspect by remember(sourceUrl) {
    mutableFloatStateOf(
      initialAspectRatio?.takeIf { it.isFinite() && it > 0.05f }
        ?: MediaAspectRatioCache.get(sourceUrl)
        ?: (4f / 3f)
    )
  }
  var videoWidthPx by remember(sourceUrl) { mutableIntStateOf(0) }
  var videoHeightPx by remember(sourceUrl) { mutableIntStateOf(0) }
  var playerRef by remember { mutableStateOf<MediaPlayer?>(null) }
  var isPrepared by remember(sourceUrl, resolvedFile?.absolutePath) { mutableStateOf(false) }
  var firstFrameRendered by remember(sourceUrl, resolvedFile?.absolutePath) { mutableStateOf(false) }
  var mountPlayer by remember(sourceUrl) { mutableStateOf(!isChatScrolling) }

  LaunchedEffect(isChatScrolling) {
    if (isChatScrolling) {
      wasScrolling = true
      mountPlayer = false
      firstFrameRendered = false
    } else {
      if (wasScrolling) {
        delay(140L)
        wasScrolling = false
      }
      mountPlayer = true
    }
  }

  LaunchedEffect(sourceUrl, localFile, allowRemoteFetch) {
    if (localFile != null && localFile.exists()) {
      resolvedFile = localFile
      return@LaunchedEffect
    }
    val currentResolved = resolvedFile
    if (currentResolved != null && currentResolved.exists()) return@LaunchedEffect
    if (!allowRemoteFetch) return@LaunchedEffect
    val fetched = GifStreamCache.resolveCachedGifFile(context, sourceUrl)
    if (fetched != null && fetched.exists()) {
      resolvedFile = fetched
    } else {
      loadFailed = true
      onError()
    }
  }

  val playerKey = remember(sourceUrl, localFile?.absolutePath) { Any() }
  var surfaceRef by remember { mutableStateOf<Surface?>(null) }

  DisposableEffect(lifecycleOwner, playerKey) {
    val obs = LifecycleEventObserver { _, event ->
      val mp = playerRef ?: return@LifecycleEventObserver
      runCatching {
        when (event) {
          Lifecycle.Event.ON_PAUSE -> if (mp.isPlaying) mp.pause()
          Lifecycle.Event.ON_RESUME -> if (!mp.isPlaying && isPrepared) mp.start()
          else -> Unit
        }
      }
    }
    lifecycleOwner.lifecycle.addObserver(obs)
    onDispose {
      GifVideoPlayerCoordinator.unregister(playerKey)
      lifecycleOwner.lifecycle.removeObserver(obs)
    }
  }

  val targetFile = resolvedFile
  val targetFileExists = remember(targetFile?.absolutePath) { targetFile?.exists() == true }
  val boxMod = if (fillContainerCrop) modifier else modifier.aspectRatio(videoAspect)
  Box(
    modifier = boxMod,
    contentAlignment = Alignment.Center,
  ) {
    if (!firstFrameRendered || !mountPlayer || loadFailed) {
      BlurredMediaBackdrop(
        thumbDataUri = thumbDataUri,
        mediaUrl = sourceUrl,
        scrimAlpha = 0.06f,
        modifier = Modifier.fillMaxSize(),
      )
    }
    if (targetFile != null && targetFileExists && !loadFailed) {
      val showStaticPreview = !mountPlayer || !firstFrameRendered
      if (mountPlayer) {
        val uri = remember(targetFile.absolutePath) { Uri.fromFile(targetFile) }
        key(targetFile.absolutePath) {
          AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
              TextureView(ctx).apply {
                val textureView = this
                surfaceTextureListener =
                  object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, w: Int, h: Int) {
                      var createdPlayer: MediaPlayer? = null
                      runCatching {
                        val outputSurface = Surface(surface)
                        surfaceRef?.let { old -> runCatching { old.release() } }
                        surfaceRef = outputSurface
                        val mp = MediaPlayer()
                        createdPlayer = mp
                        playerRef = mp
                        mp.apply {
                          setSurface(outputSurface)
                          setDataSource(ctx, uri)
                          isLooping = true
                          setVolume(0f, 0f)
                          setOnInfoListener { infoPlayer, what, _ ->
                            if (playerRef === infoPlayer && what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                              firstFrameRendered = true
                            }
                            false
                          }
                          setOnVideoSizeChangedListener { _, vw, vh ->
                            if (playerRef === mp && vw > 0 && vh > 0) {
                              videoWidthPx = vw
                              videoHeightPx = vh
                              val ratio = vw.toFloat() / vh.toFloat()
                              MediaAspectRatioCache.put(sourceUrl, ratio)
                              videoAspect = ratio.coerceIn(0.45f, 2.35f)
                              onVideoAspectResolved?.invoke(ratio)
                              if (fillContainerCrop) {
                                textureView.post { applyTextureViewCenterCrop(textureView, vw, vh) }
                              }
                            }
                          }
                          setOnPreparedListener { prepared ->
                            if (playerRef !== prepared) return@setOnPreparedListener
                            if (prepared.videoWidth > 0 && prepared.videoHeight > 0) {
                              val vw = prepared.videoWidth
                              val vh = prepared.videoHeight
                              videoWidthPx = vw
                              videoHeightPx = vh
                              val ratio = vw.toFloat() / vh.toFloat()
                              MediaAspectRatioCache.put(sourceUrl, ratio)
                              videoAspect = ratio.coerceIn(0.45f, 2.35f)
                              onVideoAspectResolved?.invoke(ratio)
                              if (fillContainerCrop) {
                                textureView.post { applyTextureViewCenterCrop(textureView, vw, vh) }
                              }
                            }
                            isPrepared = true
                            runCatching { prepared.start() }
                          }
                          setOnCompletionListener { completed ->
                            if (playerRef === completed && isPrepared) {
                              runCatching {
                                completed.seekTo(0)
                                completed.start()
                              }
                            }
                          }
                          setOnErrorListener { errored, _, _ ->
                            if (playerRef === errored) {
                              loadFailed = true
                              onError()
                            }
                            true
                          }
                          prepareAsync()
                        }
                        GifVideoPlayerCoordinator.register(playerKey) {
                          runCatching { mp.stop() }
                          runCatching { mp.release() }
                          if (playerRef === mp) {
                            playerRef = null
                            isPrepared = false
                            firstFrameRendered = false
                          }
                          surfaceRef?.let { old -> runCatching { old.release() } }
                          surfaceRef = null
                        }
                      }.onFailure {
                        createdPlayer?.let { mp ->
                          if (playerRef === mp) playerRef = null
                          runCatching { mp.release() }
                        }
                        surfaceRef?.let { old -> runCatching { old.release() } }
                        surfaceRef = null
                        loadFailed = true
                        onError()
                      }
                    }

                    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, w: Int, h: Int) {
                      if (fillContainerCrop && videoWidthPx > 0 && videoHeightPx > 0) {
                        applyTextureViewCenterCrop(textureView, videoWidthPx, videoHeightPx)
                      }
                    }

                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                      GifVideoPlayerCoordinator.unregister(playerKey)
                      val mp = playerRef
                      playerRef = null
                      isPrepared = false
                      firstFrameRendered = false
                      if (mp != null) {
                        runCatching { mp.stop() }
                        runCatching { mp.release() }
                      }
                      surfaceRef?.let { old -> runCatching { old.release() } }
                      surfaceRef = null
                      return true
                    }

                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
                      if (isPrepared && !firstFrameRendered) {
                        firstFrameRendered = true
                      }
                    }
                  }
              }
            },
            onRelease = {
              GifVideoPlayerCoordinator.unregister(playerKey)
              val mp = playerRef
              playerRef = null
              isPrepared = false
              firstFrameRendered = false
              if (mp != null) {
                runCatching { mp.stop() }
                runCatching { mp.release() }
              }
              surfaceRef?.let { old -> runCatching { old.release() } }
              surfaceRef = null
            },
          )
        }
      }
      if (showStaticPreview) {
        val gifThumbDim = if (CardinalApplication.effectiveUltraLowEnd) 280 else 420
        val thumbReq =
          remember(targetFile.absolutePath, sourceUrl, context, gifThumbDim) {
            ImageRequest.Builder(context)
              .data(targetFile)
              .memoryCacheKey("${sourceUrl}_preview_0")
              .videoFrameMillis(0L)
              .size(coil.size.Size(gifThumbDim, gifThumbDim))
              .scale(coil.size.Scale.FILL)
              .precision(Precision.AUTOMATIC)
              .apply {
                if (CardinalApplication.effectiveLowRam) bitmapConfig(Bitmap.Config.RGB_565)
              }
              .crossfade(false)
              .build()
          }
        AsyncImage(
          model = thumbReq,
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }

    if (mountPlayer && !loadFailed && !isPrepared && targetFile == null && thumbDataUri.isNullOrBlank()) {
      CircularProgressIndicator(
        color = Color.White,
        strokeWidth = 2.2.dp,
        modifier = Modifier.size(26.dp),
      )
    }
  }
}

@Media3OptIn(UnstableApi::class)
@Composable
fun CardinalVideoPlayerDialog(
  localFile: File?,
  streamUrl: String,
  title: String,
  downloadState: DownloadState = DownloadState.Idle,
  isDownloaded: Boolean = localFile != null,
  onStartDownload: () -> Unit = {},
  onCancelDownload: () -> Unit = {},
  onDismiss: () -> Unit,
  onSaveToGallery: (() -> Unit)? = null,
  onOpenExternal: () -> Unit = {},
  onOpenWebView: (() -> Unit)? = null,
) {
  val context = LocalContext.current
  val app = remember(context) { context.applicationContext as CardinalApplication }
  val scope = rememberCoroutineScope()
  val speeds = remember { listOf(0.5f, 1.0f, 1.5f, 2.0f) }
  var speedIndex by remember { mutableIntStateOf(1) }
  var isMuted by remember { mutableStateOf(false) }
  var isBuffering by remember { mutableStateOf(true) }
  var errorText by remember { mutableStateOf<String?>(null) }
  var retryNonce by remember { mutableIntStateOf(0) }
  var bypassCache by remember(streamUrl, localFile) { mutableStateOf(false) }
  var useSelfReferer by remember(streamUrl, localFile) { mutableStateOf(false) }
  var autoRetryCount by remember(streamUrl, localFile) { mutableIntStateOf(0) }
  var pendingDelayedRetryMs by remember(streamUrl, localFile) { mutableLongStateOf(0L) }
  var htmlFallbackTried by remember(streamUrl, localFile) { mutableStateOf(false) }
  var forceHtmlResolve by remember(streamUrl, localFile) { mutableStateOf(false) }
  var resumePositionMs by remember(streamUrl, localFile) { mutableLongStateOf(0L) }
  var showSlowServerHint by remember { mutableStateOf(false) }

  val useLocal =
    remember(localFile?.absolutePath) {
      localFile != null && localFile.exists() && localFile.length() > 1024L
    }
  val isDirectLink = remember(streamUrl) { HtmlVideoUrlResolver.isDirectVideoUrl(streamUrl) }
  var resolvedUrl by remember(streamUrl, useLocal, retryNonce) { mutableStateOf(streamUrl) }
  var resolvedReferer by remember(streamUrl, useLocal, retryNonce) { mutableStateOf<String?>(null) }
  var isResolvingLink by remember(streamUrl, useLocal, retryNonce, forceHtmlResolve) {
    mutableStateOf(!useLocal && (!isDirectLink || forceHtmlResolve))
  }

  LaunchedEffect(streamUrl, useLocal, retryNonce, forceHtmlResolve) {
    if (useLocal) {
      resolvedUrl = streamUrl
      resolvedReferer = null
      isResolvingLink = false
    } else if (isDirectLink && !forceHtmlResolve) {
      // Zero-delay startup for direct .mp4/.webm/.m3u8 links (skip pre-probe)
      resolvedUrl = streamUrl
      resolvedReferer = null
      isResolvingLink = false
    } else {
      isResolvingLink = true
      val videoClient = CardinalVideoCache.getVideoOkHttpClient(context)
      val res =
        HtmlVideoUrlResolver.resolveIfNeeded(
          url = streamUrl,
          baseClient = videoClient,
          forceRefresh = forceHtmlResolve,
        )
      resolvedUrl = res.directUrl
      resolvedReferer = res.referer
      isResolvingLink = false
    }
  }

  val activeReferer =
    when {
      useLocal -> null
      useSelfReferer -> HtmlVideoUrlResolver.originForUrl(resolvedUrl)
      else -> resolvedReferer
    }

  val playbackUri = remember(useLocal, localFile, resolvedUrl) {
    if (useLocal && localFile != null) Uri.fromFile(localFile) else Uri.parse(resolvedUrl)
  }

  val exoPlayer =
    remember(playbackUri, activeReferer, retryNonce, bypassCache, isResolvingLink) {
      if (isResolvingLink) {
        null
      } else {
        val ultraLitePlayer = CardinalApplication.effectiveUltraLowEnd
        val lowRam = CardinalApplication.effectiveLowRam
        val loadControl =
          DefaultLoadControl.Builder()
            .setBufferDurationsMs(
              when {
                ultraLitePlayer -> 8_000
                lowRam -> 12_000
                else -> 15_000
              },
              when {
                ultraLitePlayer -> 20_000
                lowRam -> 30_000
                else -> 60_000
              },
              1_200,
              2_500,
            )
            .build()
        ExoPlayer.Builder(context)
          .setLoadControl(loadControl)
          .build()
          .apply {
            val dataSourceFactory =
              when {
                useLocal -> DefaultDataSource.Factory(context)
                bypassCache ->
                  CardinalVideoCache.createDirectDataSourceFactory(
                    app.sharedOkHttpClient,
                    referer = activeReferer,
                    includeOrigin = true,
                  )
                else ->
                  CardinalVideoCache.createDataSourceFactory(
                    context,
                    app.sharedOkHttpClient,
                    referer = activeReferer,
                    includeOrigin = true,
                  )
              }
            val mediaSource =
              DefaultMediaSourceFactory(dataSourceFactory)
                .setLoadErrorHandlingPolicy(CardinalVideoCache.SlowServerLoadErrorHandlingPolicy())
                .createMediaSource(MediaItem.fromUri(playbackUri))
            setMediaSource(mediaSource)
            if (resumePositionMs > 0L) {
              seekTo(resumePositionMs)
            }
            setPlaybackSpeed(speeds[speedIndex])
            volume = if (isMuted) 0f else 1f
            playWhenReady = true
            prepare()
          }
      }
    }

  val playerLifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
  DisposableEffect(exoPlayer, playerLifecycleOwner) {
    val playerInstance = exoPlayer ?: return@DisposableEffect onDispose {}
    val lifecycleObserver = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
        runCatching { playerInstance.pause() }
      }
    }
    playerLifecycleOwner.lifecycle.addObserver(lifecycleObserver)
    val listener =
      object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
          isBuffering = playbackState == Player.STATE_BUFFERING
          if (playbackState == Player.STATE_READY) {
            errorText = null
            showSlowServerHint = false
            pendingDelayedRetryMs = 0L
          }
        }

        override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
          if (videoSize.width > 0 && videoSize.height > 0) {
            MediaAspectRatioCache.putDimensions(streamUrl, videoSize.width, videoSize.height)
          }
        }

        override fun onPlayerError(error: PlaybackException) {
          val isParseOrFormatError =
            generateSequence<Throwable>(error) { it.cause }.any { t ->
              val name = t.javaClass.simpleName
              name.contains("UnrecognizedInputFormatException") ||
                name.contains("ParserException") ||
                (t.message?.contains("html", ignoreCase = true) == true)
            }

          if (!useLocal && isParseOrFormatError && !htmlFallbackTried) {
            htmlFallbackTried = true
            resumePositionMs = 0L
            isBuffering = true
            isResolvingLink = true
            errorText = null
            scope.launch {
              val videoClient = CardinalVideoCache.getVideoOkHttpClient(context)
              val res =
                HtmlVideoUrlResolver.resolveIfNeeded(
                  url = streamUrl,
                  baseClient = videoClient,
                  forceRefresh = true,
                )
              if (res.wasHtmlWrapper || res.directUrl != resolvedUrl || res.referer != resolvedReferer) {
                resolvedUrl = res.directUrl
                resolvedReferer = res.referer
                forceHtmlResolve = true
                bypassCache = false
                useSelfReferer = false
                isResolvingLink = false
                retryNonce++
              } else {
                isResolvingLink = false
                isBuffering = false
                errorText = "پخش ویدیو با خطا مواجه شد. اتصال اینترنت یا پخش‌کننده گوشی را بررسی کنید."
              }
            }
            return
          }

          if (!useLocal && autoRetryCount < 4) {
            resumePositionMs = playerInstance.currentPosition.coerceAtLeast(0L)
            isBuffering = true
            errorText = null
            val nextAttempt = autoRetryCount + 1
            autoRetryCount = nextAttempt
            when (nextAttempt) {
              1 -> {
                // Stage 1: transient reconnect on current source
                pendingDelayedRetryMs = 1_200L
              }
              2 -> {
                // Stage 2: bypass SimpleCache Range chunking
                bypassCache = true
                pendingDelayedRetryMs = 2_500L
              }
              3 -> {
                // Stage 3: bypass cache + self Referer/Origin for hotlink-protected CDNs
                bypassCache = true
                useSelfReferer = true
                pendingDelayedRetryMs = 4_000L
              }
              else -> {
                // Stage 4: clean direct retry without Referer
                bypassCache = true
                useSelfReferer = false
                pendingDelayedRetryMs = 6_000L
              }
            }
            return
          }
          isBuffering = false
          showSlowServerHint = false
          pendingDelayedRetryMs = 0L
          errorText = "پخش ویدیو با خطا مواجه شد. اتصال اینترنت یا پخش‌کننده گوشی را بررسی کنید."
        }
      }
    playerInstance.addListener(listener)
    onDispose {
      playerLifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
      playerInstance.removeListener(listener)
      runCatching { playerInstance.release() }
    }
  }

  LaunchedEffect(pendingDelayedRetryMs) {
    val waitMs = pendingDelayedRetryMs
    if (waitMs > 0L) {
      delay(waitMs)
      pendingDelayedRetryMs = 0L
      retryNonce++
    }
  }

  LaunchedEffect(isResolvingLink, isBuffering, errorText, retryNonce, bypassCache, useSelfReferer, pendingDelayedRetryMs) {
    showSlowServerHint = false
    if ((isResolvingLink || isBuffering) && errorText == null) {
      delay(4_000L)
      showSlowServerHint = true
    }
  }

  LaunchedEffect(speedIndex, exoPlayer) {
    exoPlayer?.setPlaybackSpeed(speeds[speedIndex])
  }

  LaunchedEffect(isMuted, exoPlayer) {
    exoPlayer?.volume = if (isMuted) 0f else 1f
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(Color.Black)
          .systemBarsPadding()
          .testTag("cardinal_video_player_dialog"),
    ) {
      if (exoPlayer != null) {
        AndroidView(
          modifier = Modifier.fillMaxSize().align(Alignment.Center),
          factory = { ctx ->
            PlayerView(ctx).apply {
              useController = true
              keepScreenOn = true
              controllerShowTimeoutMs = 3000
              player = exoPlayer
            }
          },
          update = { view ->
            if (view.player !== exoPlayer) {
              view.player = exoPlayer
            }
          },
          onRelease = { view ->
            view.player = null
          },
        )
      }

      if ((isResolvingLink || isBuffering) && errorText == null) {
        Column(
          modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          CircularProgressIndicator(
            color = Color.White,
            strokeWidth = 3.dp,
            modifier = Modifier.size(42.dp),
          )
          if (showSlowServerHint) {
            Surface(
              color = Color.Black.copy(alpha = 0.62f),
              shape = RoundedCornerShape(12.dp),
            ) {
              Text(
                text = "اتصال به سرور کند است، در حال بارگذاری ویدیو...",
                color = Color.White.copy(alpha = 0.92f),
                style = MaterialTheme.typography.bodySmall,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
              )
            }
          }
        }
      }

      errorText?.let { msg ->
        Surface(
          color = Color.Black.copy(alpha = 0.82f),
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp),
        ) {
          Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              Icons.Default.ErrorOutline,
              contentDescription = null,
              tint = Color(0xFFFCA5A5),
              modifier = Modifier.size(34.dp),
            )
            Text(
              text = msg,
              color = Color.White,
              style = MaterialTheme.typography.bodyMedium,
              textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              Button(
                onClick = {
                  resumePositionMs = 0L
                  bypassCache = false
                  useSelfReferer = false
                  autoRetryCount = 0
                  pendingDelayedRetryMs = 0L
                  htmlFallbackTried = false
                  forceHtmlResolve = false
                  errorText = null
                  isBuffering = true
                  retryNonce++
                },
                modifier = Modifier.testTag("video_player_retry_btn"),
              ) {
                Text("تلاش مجدد")
              }
              OutlinedButton(
                onClick = onOpenExternal,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
              ) {
                Text("باز کردن با پخش‌کننده گوشی")
              }
            }
            if (onOpenWebView != null) {
              OutlinedButton(
                onClick = onOpenWebView,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                modifier = Modifier.testTag("video_player_error_webview_btn"),
              ) {
                Icon(
                  Icons.Rounded.OpenInBrowser,
                  contentDescription = null,
                  tint = Color.White,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.size(6.dp))
                Text("باز کردن در مرورگر")
              }
            }
          }
        }
      }

      Surface(
        color = Color.Black.copy(alpha = 0.68f),
        modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(onClick = onDismiss) {
            Icon(Icons.Default.Close, contentDescription = "بستن", tint = Color.White)
          }
          Text(
            text = title,
            color = Color.White,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
          )
          Surface(
            color = Color.White.copy(alpha = 0.16f),
            shape = RoundedCornerShape(999.dp),
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(999.dp))
                .clickable { speedIndex = (speedIndex + 1) % speeds.size }
                .testTag("video_player_speed_btn"),
          ) {
            val spd = speeds[speedIndex]
            val spdLabel = if (spd % 1f == 0f) "${spd.toInt()}x" else "${spd}x"
            Text(
              text = spdLabel,
              color = Color.White,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
          }
          IconButton(
            onClick = { isMuted = !isMuted },
            modifier = Modifier.testTag("video_player_mute_btn"),
          ) {
            Icon(
              imageVector =
                if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff
                else Icons.AutoMirrored.Rounded.VolumeUp,
              contentDescription = if (isMuted) "وصل صدا" else "بی‌صدا",
              tint = Color.White,
            )
          }
          if (onOpenWebView != null) {
            IconButton(
              onClick = onOpenWebView,
              modifier = Modifier.testTag("video_player_webview_btn"),
            ) {
              Icon(Icons.Rounded.OpenInBrowser, contentDescription = "باز کردن در مرورگر", tint = Color.White)
            }
          }
          if (!isDownloaded) {
            val dl = downloadState as? DownloadState.Downloading
            if (dl != null) {
              IconButton(
                onClick = onCancelDownload,
                modifier = Modifier.testTag("video_player_cancel_dl_btn"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  CircularProgressIndicator(
                    progress = { dl.progress.coerceIn(0.05f, 1f) },
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.25f),
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(24.dp),
                  )
                  Icon(
                    Icons.Default.Close,
                    contentDescription = "لغو دانلود",
                    tint = Color.White,
                    modifier = Modifier.size(12.dp),
                  )
                }
              }
            } else {
              IconButton(
                onClick = onStartDownload,
                modifier = Modifier.testTag("video_player_download_btn"),
              ) {
                Icon(Icons.Rounded.Download, contentDescription = "دانلود ویدیو", tint = Color.White)
              }
            }
          } else if (onSaveToGallery != null) {
            IconButton(onClick = onSaveToGallery) {
              Icon(Icons.Rounded.SaveAlt, contentDescription = "ذخیره در گالری", tint = Color.White)
            }
          }
          IconButton(onClick = onOpenExternal) {
            Icon(Icons.Rounded.OpenInNew, contentDescription = "باز کردن در پخش‌کننده دستگاه", tint = Color.White)
          }
        }
      }
    }
  }
}

@Composable
fun AvatarLightboxDialog(
  imageUrl: String,
  title: String,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  @Suppress("DEPRECATION")
  val clipboard = LocalClipboardManager.current
  val safeUrl = remember(imageUrl) { Formatters.resolveMediaUrl(imageUrl) ?: imageUrl }
  MediaLightboxDialog(
    url = safeUrl,
    title = title,
    onDismiss = onDismiss,
    onCopyLink = {
      clipboard.setText(AnnotatedString(safeUrl))
      Toast.makeText(context, "لینک تصویر کپی شد.", Toast.LENGTH_SHORT).show()
    },
    onOpenExternal = {
      runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl))) }
    },
  )
}

@Composable
fun MediaLightboxDialog(
  url: String,
  title: String,
  onDismiss: () -> Unit,
  onCopyLink: () -> Unit,
  onOpenExternal: () -> Unit,
  localFilePath: String? = null,
  localFile: File? = null,
  onSaveToGallery: (() -> Unit)? = null,
  onShare: (() -> Unit)? = null,
  isGif: Boolean = false,
  isVideoGif: Boolean = false,
  onSaveGif: (() -> Unit)? = null,
) {
  var scale by remember { mutableFloatStateOf(1f) }
  var offset by remember { mutableStateOf(Offset.Zero) }
  var dismissDragY by remember { mutableFloatStateOf(0f) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    val bgAlpha = (0.96f - (kotlin.math.abs(dismissDragY) / 900f).coerceIn(0f, 0.45f))
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(Color.Black.copy(alpha = bgAlpha))
          .systemBarsPadding()
    ) {
      Box(
        modifier =
          Modifier.fillMaxSize()
            .pointerInput(Unit) {
              detectTapGestures(
                onDoubleTap = {
                  if (scale > 1.05f) {
                    scale = 1f
                    offset = Offset.Zero
                  } else {
                    scale = 2.5f
                  }
                }
              )
            }
            .pointerInput(Unit) {
              detectVerticalDragGestures(
                onDragEnd = {
                  if (scale <= 1.05f && kotlin.math.abs(dismissDragY) > 180f) {
                    onDismiss()
                  } else {
                    dismissDragY = 0f
                  }
                },
                onDragCancel = { dismissDragY = 0f },
                onVerticalDrag = { _, dragAmount ->
                  if (scale <= 1.05f) {
                    dismissDragY += dragAmount
                  }
                },
              )
            }
            .pointerInput(Unit) {
              detectTransformGestures { _, pan, zoom, _ ->
                val newScale = (scale * zoom).coerceIn(1f, 5f)
                scale = newScale
                offset =
                  if (newScale > 1.02f) {
                    Offset(
                      x = (offset.x + pan.x).coerceIn(-900f, 900f),
                      y = (offset.y + pan.y).coerceIn(-900f, 900f),
                    )
                  } else {
                    Offset.Zero
                  }
              }
            },
        contentAlignment = Alignment.Center,
      ) {
        val context = LocalContext.current
        var lightboxLoading by remember(url) { mutableStateOf(true) }
        var lightboxError by remember(url) { mutableStateOf(false) }
        val dataBitmap = rememberDataUriImageBitmap(url, maxDim = 1024, useCache = false)

        if (dataBitmap != null) {
          lightboxLoading = false
          lightboxError = false
          Image(
            bitmap = dataBitmap,
            contentDescription = title,
            contentScale = ContentScale.Fit,
            modifier =
              Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y + dismissDragY
              },
          )
        } else if (isGif && isVideoGif) {
          lightboxLoading = false
          val resolvedLocal = remember(localFilePath, localFile) {
            localFile ?: localFilePath?.let { File(it) }?.takeIf { it.exists() }
          }
          LoopingGifVideoBox(
            sourceUrl = url,
            localFile = resolvedLocal,
            modifier =
              Modifier.fillMaxWidth().graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y + dismissDragY
              },
            onError = { lightboxError = true },
          )
        } else {
          val resolvedLocal = remember(localFilePath, localFile) {
            localFile ?: localFilePath?.let { File(it) }?.takeIf { it.exists() }
          }
          val modelData: Any = resolvedLocal ?: url
          val ultraLiteLb = CardinalApplication.effectiveUltraLowEnd
          val lowRamLb = CardinalApplication.effectiveLowRam
          val lightboxReq =
            remember(modelData, isGif, context, ultraLiteLb, lowRamLb) {
              ImageRequest.Builder(context)
                .data(modelData)
                .apply {
                  if (isGif) {
                    memoryCacheKey("${modelData}_lb_loop")
                    allowHardware(false)
                    repeatCount(-1)
                  }
                  if (ultraLiteLb) {
                    size(coil.size.Size(1080, 1080))
                    precision(Precision.INEXACT)
                    bitmapConfig(Bitmap.Config.RGB_565)
                  } else if (lowRamLb) {
                    size(coil.size.Size(1440, 1440))
                    precision(Precision.INEXACT)
                  }
                }
                .crossfade(if (isGif || lowRamLb) 0 else 200)
                .build()
            }
          AsyncImage(
            model = lightboxReq,
            contentDescription = title,
            contentScale = ContentScale.Fit,
            onState = { st ->
              lightboxLoading = st is AsyncImagePainter.State.Loading
              lightboxError = st is AsyncImagePainter.State.Error
            },
            modifier =
              Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y + dismissDragY
              },
          )
        }

        if (lightboxLoading) {
          CircularProgressIndicator(color = Color.White)
        } else if (lightboxError) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Default.BrokenImage,
              contentDescription = null,
              tint = Color.White.copy(alpha = 0.75f),
              modifier = Modifier.size(40.dp),
            )
            Text(
              text = "بارگذاری تصویر امکان‌پذیر نشد",
              color = Color.White.copy(alpha = 0.85f),
              style = MaterialTheme.typography.bodyMedium,
            )
            FilledTonalButton(onClick = onOpenExternal) { Text("باز کردن در مرورگر") }
          }
        }
      }

      Surface(
        color = Color.Black.copy(alpha = 0.65f),
        modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(onClick = onDismiss) {
            Icon(Icons.Default.Close, contentDescription = "بستن", tint = Color.White)
          }
          Text(
            text = title,
            color = Color.White,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
          )
          if (onSaveGif != null) {
            IconButton(onClick = onSaveGif) {
              Icon(Icons.Rounded.Star, contentDescription = "ذخیره در گیف‌های من", tint = Color(0xFFFACC15))
            }
          }
          if (onShare != null) {
            IconButton(onClick = onShare) {
              Icon(Icons.Rounded.Share, contentDescription = "اشتراک‌گذاری", tint = Color.White)
            }
          }
          if (onSaveToGallery != null) {
            IconButton(onClick = onSaveToGallery) {
              Icon(Icons.Rounded.SaveAlt, contentDescription = "ذخیره در گالری", tint = Color.White)
            }
          }
          IconButton(onClick = onCopyLink) {
            Icon(Icons.Default.ContentCopy, contentDescription = "کپی لینک", tint = Color.White)
          }
          IconButton(onClick = onOpenExternal) {
            Icon(Icons.Rounded.Download, contentDescription = "دانلود درون‌برنامه‌ای", tint = Color.White)
          }
        }
      }
    }
  }
}

private val INVITE_CODE_REGEX =
  Regex(
    """(?:https?://[^\s<>"']+(?:[#?&]join=|(?:/chats)?/invite/)|(?<![A-Za-z0-9_])[#?&]join=)([A-Za-z0-9_-]{4,128})(?:/\d+)?""",
    RegexOption.IGNORE_CASE,
  )

fun extractInviteCodesFromBody(body: String): List<String> {
  if (!body.contains("join=", ignoreCase = true) && !body.contains("/invite/", ignoreCase = true)) {
    return emptyList()
  }
  return INVITE_CODE_REGEX.findAll(body)
    .map { AdTargetParser.trimTrailingPunctuation(it.groupValues[1]) }
    .filter { it.isNotBlank() }
    .distinct()
    .toList()
}

fun extractGlassLinksFromBody(body: String): List<Pair<String, String>> =
  com.example.util.GlassButtonParser.parse(body).buttons.map { it.label to it.url }

/**
 * Client-side safe Markdown & entity renderer (Section 6.4 ب).
 * Uses Text + onTextLayout + pointerInput so tapping plain text delegates to [onPlainTextClick]
 * while spoilers, @mentions, #join= codes, and URLs handle their own taps without triggering the menu.
 */
private sealed interface RichMessageSegment {
  data class Text(val value: String) : RichMessageSegment
  data class CodeBlock(val language: String?, val code: String) : RichMessageSegment
}

private val FENCED_CODE_BLOCK_REGEX =
  Regex("""```([a-zA-Z0-9_+#.-]*)[^\S\n]*\n?([\s\S]*?)```""")

private val RICH_SEGMENTS_CACHE = LruCache<String, List<RichMessageSegment>>(250)

fun trimRichTextCaches(aggressive: Boolean) {
  if (aggressive) {
    RICH_SEGMENTS_CACHE.evictAll()
    RICH_MESSAGE_CACHE.evictAll()
  } else {
    RICH_SEGMENTS_CACHE.trimToSize(64)
    RICH_MESSAGE_CACHE.trimToSize(100)
  }
}

private fun parseRichMessageSegments(raw: String): List<RichMessageSegment> {
  if (!raw.contains("```")) return listOf(RichMessageSegment.Text(raw))
  RICH_SEGMENTS_CACHE.get(raw)?.let { return it }
  val out = mutableListOf<RichMessageSegment>()
  var lastIdx = 0
  for (match in FENCED_CODE_BLOCK_REGEX.findAll(raw)) {
    if (match.range.first > lastIdx) {
      val before = raw.substring(lastIdx, match.range.first).trim('\n')
      if (before.isNotEmpty()) out.add(RichMessageSegment.Text(before))
    }
    val lang = match.groups[1]?.value?.trim()?.takeIf { it.isNotBlank() }
    val code = match.groups[2]?.value?.trimEnd('\n').orEmpty()
    out.add(RichMessageSegment.CodeBlock(language = lang, code = code))
    lastIdx = match.range.last + 1
  }
  if (lastIdx < raw.length) {
    val after = raw.substring(lastIdx).trim('\n')
    if (after.isNotEmpty()) out.add(RichMessageSegment.Text(after))
  }
  val result = out.ifEmpty { listOf(RichMessageSegment.Text(raw)) }
  RICH_SEGMENTS_CACHE.put(raw, result)
  return result
}

@Composable
fun RichMessageText(
  text: String,
  textColor: Color,
  linkColor: Color = MaterialTheme.colorScheme.secondary,
  fontSize: TextUnit = TextUnit.Unspecified,
  onUsernameClick: (String) -> Unit,
  onInviteCodeClick: (String) -> Unit,
  onUrlClick: (String) -> Unit,
  onHashtagClick: (String) -> Unit = {},
  onPermalinkClick: ((handle: String, postId: Long) -> Unit)? = null,
  onPlainTextClick: () -> Unit = {},
  onDoubleTap: (() -> Unit)? = null,
  onLongPress: (() -> Unit)? = null,
  highlightUsername: String? = null,
  modifier: Modifier = Modifier,
) {
  val hasCodeBlock = remember(text) { text.contains("```") }
  if (!hasCodeBlock) {
    RichTextParagraph(
      text = text,
      textColor = textColor,
      linkColor = linkColor,
      fontSize = fontSize,
      onUsernameClick = onUsernameClick,
      onInviteCodeClick = onInviteCodeClick,
      onUrlClick = onUrlClick,
      onHashtagClick = onHashtagClick,
      onPermalinkClick = onPermalinkClick,
      onPlainTextClick = onPlainTextClick,
      onDoubleTap = onDoubleTap,
      onLongPress = onLongPress,
      highlightUsername = highlightUsername,
      modifier = modifier,
    )
    return
  }
  val segments = remember(text) { parseRichMessageSegments(text) }
  if (segments.size == 1 && segments[0] is RichMessageSegment.Text) {
    RichTextParagraph(
      text = (segments[0] as RichMessageSegment.Text).value,
      textColor = textColor,
      linkColor = linkColor,
      fontSize = fontSize,
      onUsernameClick = onUsernameClick,
      onInviteCodeClick = onInviteCodeClick,
      onUrlClick = onUrlClick,
      onHashtagClick = onHashtagClick,
      onPermalinkClick = onPermalinkClick,
      onPlainTextClick = onPlainTextClick,
      onDoubleTap = onDoubleTap,
      onLongPress = onLongPress,
      highlightUsername = highlightUsername,
      modifier = modifier,
    )
    return
  }

  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    segments.forEach { seg ->
      when (seg) {
        is RichMessageSegment.Text -> {
          RichTextParagraph(
            text = seg.value,
            textColor = textColor,
            linkColor = linkColor,
            fontSize = fontSize,
            onUsernameClick = onUsernameClick,
            onInviteCodeClick = onInviteCodeClick,
            onUrlClick = onUrlClick,
            onHashtagClick = onHashtagClick,
            onPermalinkClick = onPermalinkClick,
            onPlainTextClick = onPlainTextClick,
            onDoubleTap = onDoubleTap,
            onLongPress = onLongPress,
            highlightUsername = highlightUsername,
          )
        }
        is RichMessageSegment.CodeBlock -> {
          RichCodeBlockCard(
            language = seg.language,
            code = seg.code,
            textColor = textColor,
            linkColor = linkColor,
            fontSize = fontSize,
          )
        }
      }
    }
  }
}

@Composable
private fun RichCodeBlockCard(
  language: String?,
  code: String,
  textColor: Color,
  linkColor: Color,
  fontSize: TextUnit,
) {
  val extColors = LocalCardinalColors.current
  @Suppress("DEPRECATION") val clipboard = LocalClipboardManager.current
  val haptic = LocalHapticFeedback.current
  val context = LocalContext.current
  var copied by remember(code) { mutableStateOf(false) }

  LaunchedEffect(copied) {
    if (copied) {
      delay(1500L)
      copied = false
    }
  }

  val cardBg = if (extColors.isDark) Color(0xFF0B0F17) else Color(0xFFEFF3F9)
  val headerBg = if (extColors.isDark) Color(0xFF151C28) else Color(0xFFE2E8F0)
  val borderColor = if (extColors.isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFCBD5E1)
  val codeTextColor = if (extColors.isDark) Color(0xFFE2E8F0) else Color(0xFF0F172A)
  val codeFontSize =
    if (fontSize != TextUnit.Unspecified) (fontSize.value * 0.86f).coerceIn(11.5f, 15.5f).sp
    else 12.5.sp

  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Surface(
      shape = RoundedCornerShape(10.dp),
      color = cardBg,
      border = BorderStroke(0.75.dp, borderColor),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .background(headerBg)
              .padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = (language?.uppercase() ?: "CODE"),
            fontFamily = FontFamily.Monospace,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = linkColor.copy(alpha = 0.9f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(6.dp))
                .clickable {
                  clipboard.setText(AnnotatedString(code))
                  haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  copied = true
                  Toast.makeText(context, "کد کپی شد", Toast.LENGTH_SHORT).show()
                }
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
              contentDescription = "کپی کد",
              tint = if (copied) OnlineEmerald else textColor.copy(alpha = 0.72f),
              modifier = Modifier.size(13.dp),
            )
            Text(
              text = if (copied) "کپی شد" else "کپی",
              fontSize = 11.sp,
              color = if (copied) OnlineEmerald else textColor.copy(alpha = 0.72f),
              fontWeight = FontWeight.Medium,
            )
          }
        }
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .horizontalScroll(rememberScrollState())
              .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
          Text(
            text = code,
            style =
              TextStyle(
                fontFamily = FontFamily.Monospace,
                color = codeTextColor,
                fontSize = codeFontSize,
                lineHeight = (codeFontSize.value * 1.48f).sp,
                textDirection = TextDirection.Ltr,
              ),
          )
        }
      }
    }
  }
}

@Composable
private fun RichTextParagraph(
  text: String,
  textColor: Color,
  linkColor: Color = MaterialTheme.colorScheme.secondary,
  fontSize: TextUnit = TextUnit.Unspecified,
  onUsernameClick: (String) -> Unit,
  onInviteCodeClick: (String) -> Unit,
  onUrlClick: (String) -> Unit,
  onHashtagClick: (String) -> Unit = {},
  onPermalinkClick: ((handle: String, postId: Long) -> Unit)? = null,
  onPlainTextClick: () -> Unit = {},
  onDoubleTap: (() -> Unit)? = null,
  onLongPress: (() -> Unit)? = null,
  highlightUsername: String? = null,
  modifier: Modifier = Modifier,
) {
  val themeBodyLarge = MaterialTheme.typography.bodyLarge
  val baseStyle =
    remember(textColor, fontSize, themeBodyLarge) {
      val key =
        RichBaseStyleKey(
          color = textColor.value.toLong(),
          fontSizeBits = if (fontSize != TextUnit.Unspecified) fontSize.value.toBits() else -1,
          baseFontSizeBits = themeBodyLarge.fontSize.value.toBits(),
          baseLineHeightBits = themeBodyLarge.lineHeight.value.toBits(),
        )
      RICH_BASE_STYLE_CACHE.get(key)
        ?: themeBodyLarge.copy(
          color = textColor,
          fontSize = if (fontSize != TextUnit.Unspecified) fontSize else themeBodyLarge.fontSize,
          lineHeight = if (fontSize != TextUnit.Unspecified) (fontSize.value * 1.48f).sp else themeBodyLarge.lineHeight,
        ).also { RICH_BASE_STYLE_CACHE.put(key, it) }
    }
  val isPlainText = remember(text) { !hasPotentialRichTokens(text) }
  if (isPlainText) {
    Text(
      text = text,
      style = baseStyle,
      modifier = modifier,
    )
    return
  }

  val cleanHighlightUser = highlightUsername?.trim()?.removePrefix("@")?.takeIf { it.isNotBlank() }
  var revealedSpoilers by remember(text) { mutableStateOf<Set<Int>>(emptySet()) }
  val codeBg = remember(textColor) { textColor.copy(alpha = 0.13f) }
  val annotated =
    remember(text, revealedSpoilers, textColor, linkColor, cleanHighlightUser, codeBg) {
      buildRichMessageAnnotatedString(
        raw = text,
        revealedSpoilers = revealedSpoilers,
        baseColor = textColor,
        linkColor = linkColor,
        codeBg = codeBg,
        highlightUsername = cleanHighlightUser,
      )
    }
  val hasClickableAnnotations =
    remember(annotated) {
      annotated.getStringAnnotations(0, annotated.length).isNotEmpty()
    }
  if (!hasClickableAnnotations) {
    Text(
      text = annotated,
      style = baseStyle,
      modifier = modifier,
    )
    return
  }

  val layoutHolder = remember(text) { TextLayoutResultHolder() }
  val latestOnUsernameClick by rememberUpdatedState(onUsernameClick)
  val latestOnInviteCodeClick by rememberUpdatedState(onInviteCodeClick)
  val latestOnUrlClick by rememberUpdatedState(onUrlClick)
  val latestOnHashtagClick by rememberUpdatedState(onHashtagClick)
  val latestOnPermalinkClick by rememberUpdatedState(onPermalinkClick)
  val latestOnPlainTextClick by rememberUpdatedState(onPlainTextClick)
  val latestOnDoubleTap by rememberUpdatedState(onDoubleTap)
  val latestOnLongPress by rememberUpdatedState(onLongPress)
  val latestAnnotated by rememberUpdatedState(annotated)

  val onTextLayoutCallback = remember(layoutHolder) { { res: TextLayoutResult -> layoutHolder.value = res } }
  val hasDoubleTap = onDoubleTap != null
  Text(
    text = annotated,
    style = baseStyle,
    onTextLayout = onTextLayoutCallback,
    modifier =
      // Keyed on text too: an edited message must not keep the old layout/spoiler state.
      modifier.pointerInput(text, hasDoubleTap) {
        detectTapGestures(
          onTap = { tapOffset ->
            val layout = layoutHolder.value
            if (layout == null) {
              latestOnPlainTextClick()
              return@detectTapGestures
            }
            val line = layout.getLineForVerticalPosition(tapOffset.y)
            val withinLineX =
              tapOffset.x >= layout.getLineLeft(line) - 10f &&
                tapOffset.x <= layout.getLineRight(line) + 10f
            val withinLineY =
              tapOffset.y >= layout.getLineTop(line) - 6f &&
                tapOffset.y <= layout.getLineBottom(line) + 6f
            if (!withinLineX || !withinLineY) {
              latestOnPlainTextClick()
              return@detectTapGestures
            }
            val currentAnnotated = latestAnnotated
            val charOffset = layout.getOffsetForPosition(tapOffset)
            val ann =
              currentAnnotated.getStringAnnotations(charOffset, charOffset).firstOrNull()
                ?: if (charOffset > 0) {
                  currentAnnotated.getStringAnnotations(charOffset - 1, charOffset - 1).firstOrNull()
                } else null
            when (ann?.tag) {
              "SPOILER" -> {
                val idx = ann.item.toIntOrNull()
                if (idx != null) {
                  revealedSpoilers =
                    if (idx in revealedSpoilers) revealedSpoilers - idx
                    else revealedSpoilers + idx
                }
              }
              "PERMALINK" -> {
                val parts = ann.item.split('/')
                val handle = parts.getOrNull(0)
                val postId = parts.getOrNull(1)?.toLongOrNull()
                val permalinkCb = latestOnPermalinkClick
                if (!handle.isNullOrBlank() && postId != null && postId > 0L && permalinkCb != null) {
                  permalinkCb(handle, postId)
                } else if (!handle.isNullOrBlank()) {
                  latestOnUsernameClick(handle)
                }
              }
              "USERNAME" -> latestOnUsernameClick(ann.item)
              "INVITE" -> latestOnInviteCodeClick(ann.item)
              "HASHTAG" -> latestOnHashtagClick(ann.item)
              "URL" -> latestOnUrlClick(ann.item)
              else -> latestOnPlainTextClick()
            }
          },
          onDoubleTap = if (hasDoubleTap) ({ latestOnDoubleTap?.invoke() }) else null,
          onLongPress = if (onLongPress != null) ({ latestOnLongPress?.invoke() }) else null,
        )
      },
  )
}

private class TextLayoutResultHolder(var value: TextLayoutResult? = null)

private fun hasPotentialRichTokens(text: String): Boolean {
  val len = text.length
  for (i in 0 until len) {
    when (text[i]) {
      '`', '@', '#', '*', '_', '~', '|' -> return true
      '>' -> if (i + 1 < len && text[i + 1] == ' ' && (i == 0 || text[i - 1] == '\n')) return true
      '?' -> if (i + 5 < len && text.startsWith("?join=", i, ignoreCase = true)) return true
      'h', 'H' -> if (i + 6 < len && (text.startsWith("http://", i, ignoreCase = true) || text.startsWith("https://", i, ignoreCase = true))) return true
      'w', 'W' -> if (i + 3 < len && text.startsWith("www.", i, ignoreCase = true)) return true
      't', 'T' -> if (i + 4 < len && text.startsWith("t.me/", i, ignoreCase = true)) return true
      'b', 'B' -> if (i + 11 < len && text.startsWith("best-zone.ir", i, ignoreCase = true)) return true
    }
  }
  return false
}

// Supports 2..32 char @mentions, bare #join/?join invites BEFORE #hashtags, ZWNJ-aware #hashtags,
// *italic* and legacy __italic__, ~~strike~~, `code`, ```block```, ||spoiler||, and > quote.
private val RICH_TOKEN_REGEX =
  Regex(
    """```(?:[a-zA-Z0-9_+-]*\n)?([\s\S]*?)```|`([^`\n]{1,300})`|https?://[^\s<]+|(?<![A-Za-z0-9._-])(?:www\.|t\.me/)[^\s<]+|(?<![A-Za-z0-9._-])best-zone\.ir(?:/[^\s<]*)?|(?<![A-Za-z0-9_])[#?]join=([A-Za-z0-9_-]{4,64})|\|\|([^\n|]{1,400})\|\||\*\*([^\n*]{1,500})\*\*|(?<!\*)\*([^\s*\n][^\n*]{0,498})\*(?!\*)|__([^\n_]{1,500})__|~~([^\n~]{1,500})~~|(?<![a-zA-Z0-9._%+-])@([a-zA-Z][a-zA-Z0-9_]{1,31})(?![a-zA-Z0-9_])|(?<![\p{L}\p{N}_\u200C])#([\p{L}\p{N}_\u200C]{2,80})""",
    RegexOption.IGNORE_CASE,
  )

private val HASH_USERNAME_REGEX = Regex("""#@([a-zA-Z][a-zA-Z0-9_]{1,31})(?:/(\d+))?""", RegexOption.IGNORE_CASE)
private val ASCII_ONLY_REGEX = Regex("""^[A-Za-z0-9_]+$""")
private val ITALIC_SPAN_STYLE =
  SpanStyle(
    fontStyle = FontStyle.Italic,
    textGeometricTransform = TextGeometricTransform(skewX = -0.22f),
  )

private data class RichTextCacheKey(
  val text: String,
  val baseColor: Long,
  val linkColor: Long,
  val codeBg: Long,
  val highlightUser: String?,
)

private data class RichBaseStyleKey(
  val color: Long,
  val fontSizeBits: Int,
  val baseFontSizeBits: Int,
  val baseLineHeightBits: Int,
)

private val RICH_BASE_STYLE_CACHE = LruCache<RichBaseStyleKey, TextStyle>(32)

private val RICH_MESSAGE_CACHE = android.util.LruCache<RichTextCacheKey, AnnotatedString>(500)

private val BOLD_SPAN_STYLE = SpanStyle(fontWeight = FontWeight.Bold)
private val STRIKE_SPAN_STYLE = SpanStyle(textDecoration = TextDecoration.LineThrough)
private val QUOTE_SKEW_TRANSFORM = TextGeometricTransform(skewX = -0.18f)

private fun buildRichMessageAnnotatedString(
  raw: String,
  revealedSpoilers: Set<Int>,
  baseColor: Color,
  linkColor: Color,
  codeBg: Color,
  highlightUsername: String? = null,
): AnnotatedString {
  val canCache = raw.length <= 2000 && revealedSpoilers.isEmpty()
  val cacheKey =
    if (canCache) {
      RichTextCacheKey(
        text = raw,
        baseColor = baseColor.value.toLong(),
        linkColor = linkColor.value.toLong(),
        codeBg = codeBg.value.toLong(),
        highlightUser = highlightUsername,
      )
    } else null
  if (cacheKey != null) {
    RICH_MESSAGE_CACHE.get(cacheKey)?.let { return it }
  }
  val codeSpanStyle = SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg, fontSize = 13.sp)
  val linkSpanStyle = SpanStyle(color = linkColor, fontWeight = FontWeight.Medium)
  val linkUnderlineSpanStyle = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)
  val built = buildAnnotatedString {
  val hasNewline = raw.indexOf('\n') >= 0
  val lineCount = if (!hasNewline) 1 else raw.count { it == '\n' } + 1
  val lines = if (!hasNewline) null else raw.split('\n')
  var spoilerCounter = 0

  for (lineIdx in 0 until lineCount) {
    val lineRaw = if (lines != null) lines[lineIdx] else raw
    val isQuote = lineRaw.trimStart().startsWith("> ")
    val lineText = if (isQuote) "▎ " + lineRaw.trimStart().removePrefix("> ") else lineRaw
    val quoteStart = length
    var lastIndex = 0

    for (match in RICH_TOKEN_REGEX.findAll(lineText)) {
      if (match.range.first > lastIndex) {
        append(lineText.substring(lastIndex, match.range.first))
      }
      val token = match.value
      val codeBlockInner = match.groups[1]?.value
      val inlineCodeInner = match.groups[2]?.value
      val bareInviteCode = match.groups[3]?.value
      val spoilerInner = match.groups[4]?.value
      val boldInner = match.groups[5]?.value
      val starItalicInner = match.groups[6]?.value
      val legacyItalicInner = match.groups[7]?.value
      val strikeInner = match.groups[8]?.value
      val mentionUsername = match.groups[9]?.value
      val hashtag = match.groups[10]?.value

      when {
        codeBlockInner != null -> {
          val start = length
          append(codeBlockInner.trimEnd('\n'))
          addStyle(codeSpanStyle, start, length)
        }
        inlineCodeInner != null -> {
          val start = length
          append(inlineCodeInner)
          addStyle(codeSpanStyle, start, length)
        }
        bareInviteCode != null -> {
          val cleanCode = AdTargetParser.trimTrailingPunctuation(bareInviteCode)
          val start = length
          append(Formatters.ltrIsolate(token))
          addStyle(linkUnderlineSpanStyle, start, length)
          addStringAnnotation("INVITE", cleanCode, start, length)
        }
        token.startsWith("http://", ignoreCase = true) ||
          token.startsWith("https://", ignoreCase = true) ||
          token.startsWith("www.", ignoreCase = true) ||
          token.startsWith("t.me/", ignoreCase = true) ||
          token.startsWith("best-zone.ir", ignoreCase = true) -> {
          val cleanUrl = AdTargetParser.trimTrailingPunctuation(Formatters.trimTrailingUrlPunctuation(token))
          val trailing = token.removePrefix(cleanUrl)
          val start = length
          append(cleanUrl)
          addStyle(linkUnderlineSpanStyle, start, length)
          val normalizedUrl =
            if (cleanUrl.startsWith("http://", ignoreCase = true) || cleanUrl.startsWith("https://", ignoreCase = true)) {
              cleanUrl
            } else {
              "https://$cleanUrl"
            }
          val joinMatch = INVITE_CODE_REGEX.find(cleanUrl)
          val userMatch = HASH_USERNAME_REGEX.find(cleanUrl)
          val postId = userMatch?.groupValues?.getOrNull(2)?.takeIf { it.isNotBlank() }
          when {
            joinMatch != null ->
              addStringAnnotation("INVITE", AdTargetParser.trimTrailingPunctuation(joinMatch.groupValues[1]), start, length)
            userMatch != null && postId != null ->
              addStringAnnotation("PERMALINK", "${userMatch.groupValues[1]}/$postId", start, length)
            userMatch != null ->
              addStringAnnotation("USERNAME", userMatch.groupValues[1], start, length)
            else -> addStringAnnotation("URL", normalizedUrl, start, length)
          }
          if (trailing.isNotEmpty()) append(trailing)
        }
        spoilerInner != null -> {
          val idx = spoilerCounter++
          val isRevealed = idx in revealedSpoilers
          val start = length
          append(spoilerInner)
          addStringAnnotation("SPOILER", idx.toString(), start, length)
          if (!isRevealed) {
            addStyle(
              SpanStyle(
                color = Color.Transparent,
                background = baseColor.copy(alpha = 0.30f),
              ),
              start,
              length,
            )
          } else {
            addStyle(SpanStyle(background = baseColor.copy(alpha = 0.11f)), start, length)
          }
        }
        boldInner != null -> {
          val start = length
          append(boldInner)
          addStyle(BOLD_SPAN_STYLE, start, length)
        }
        starItalicInner != null -> {
          val start = length
          append(starItalicInner)
          addStyle(ITALIC_SPAN_STYLE, start, length)
        }
        legacyItalicInner != null -> {
          val start = length
          append(legacyItalicInner)
          addStyle(ITALIC_SPAN_STYLE, start, length)
        }
        strikeInner != null -> {
          val start = length
          append(strikeInner)
          addStyle(STRIKE_SPAN_STYLE, start, length)
        }
        mentionUsername != null -> {
          val start = length
          val isSelfMention =
            highlightUsername != null && mentionUsername.equals(highlightUsername, ignoreCase = true)
          append(Formatters.ltrIsolate("@$mentionUsername"))
          addStyle(
            if (isSelfMention) {
              SpanStyle(
                color = Color.White,
                fontWeight = FontWeight.Bold,
                background = linkColor.copy(alpha = 0.72f),
              )
            } else {
              linkSpanStyle
            },
            start,
            length,
          )
          addStringAnnotation("USERNAME", mentionUsername, start, length)
        }
        hashtag != null -> {
          val cleanedTag = hashtag.trimEnd('\u200C')
          val start = length
          val display =
            if (ASCII_ONLY_REGEX.matches(cleanedTag)) Formatters.ltrIsolate("#$cleanedTag")
            else "#$cleanedTag"
          append(display)
          addStyle(linkSpanStyle, start, length)
          addStringAnnotation("HASHTAG", "#$cleanedTag", start, length)
        }
        else -> append(token)
      }
      lastIndex = match.range.last + 1
    }
    if (lastIndex < lineText.length) {
      append(lineText.substring(lastIndex))
    }
    if (isQuote && length > quoteStart) {
      addStyle(
        SpanStyle(
          fontStyle = FontStyle.Italic,
          textGeometricTransform = QUOTE_SKEW_TRANSFORM,
          color = baseColor.copy(alpha = 0.85f),
        ),
        quoteStart,
        length,
      )
    }
    if (lineIdx < lineCount - 1) append('\n')
  }
  }
  if (cacheKey != null) {
    RICH_MESSAGE_CACHE.put(cacheKey, built)
  }
  return built
}

/**
 * Shared 100% opaque Cardinal dialog surface with darkened scrim and rounded chrome.
 * Ensures dialogs never appear muddy/translucent over chat wallpapers or message lists.
 */
@Composable
fun CardinalAlertDialog(
  onDismissRequest: () -> Unit,
  title: (@Composable () -> Unit)? = null,
  text: (@Composable () -> Unit)? = null,
  confirmButton: @Composable () -> Unit,
  dismissButton: (@Composable () -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val extColors = LocalCardinalColors.current
  val dialogBg = if (extColors.isDark) Color(0xFF1C2130) else Color.White
  val dialogBorder = if (extColors.isDark) Color(0x2EFFFFFF) else Color(0x1F0F172A)

  Dialog(
    onDismissRequest = onDismissRequest,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color.Black.copy(alpha = 0.65f))
        .clickable(
          interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
          indication = null,
          onClick = onDismissRequest,
        )
        .systemBarsPadding()
        .imePadding()
        .padding(horizontal = 24.dp, vertical = 20.dp),
      contentAlignment = Alignment.Center,
    ) {
      Surface(
        modifier = modifier
          .fillMaxWidth()
          .widthIn(max = 420.dp)
          .clickable(
            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
            indication = null,
            onClick = {},
          ),
        shape = RoundedCornerShape(24.dp),
        color = dialogBg,
        contentColor = extColors.textPrimary,
        tonalElevation = 0.dp,
        shadowElevation = 18.dp,
        border = BorderStroke(1.dp, dialogBorder),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          if (title != null) {
            ProvideTextStyle(
              value = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = extColors.textPrimary,
              )
            ) {
              title()
            }
          }
          if (text != null) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f, fill = false)) {
              ProvideTextStyle(
                value = MaterialTheme.typography.bodyMedium.copy(
                  color = extColors.textPrimary.copy(alpha = 0.90f),
                )
              ) {
                text()
              }
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (dismissButton != null) {
              dismissButton()
            }
            confirmButton()
          }
        }
      }
    }
  }
}

/**
 * Shared recessed high-contrast TextField for dialogs and forms.
 * Keeps explicit border, recessed fill, and optional LTR layout/direction for handles, phones, URLs, and dates.
 */
@Composable
fun CardinalTextField(
  value: String,
  onValueChange: (String) -> Unit,
  modifier: Modifier = Modifier,
  label: (@Composable () -> Unit)? = null,
  placeholder: (@Composable () -> Unit)? = null,
  leadingIcon: (@Composable () -> Unit)? = null,
  trailingIcon: (@Composable () -> Unit)? = null,
  singleLine: Boolean = true,
  maxLines: Int = if (singleLine) 1 else 6,
  minLines: Int = 1,
  enabled: Boolean = true,
  isError: Boolean = false,
  isLtr: Boolean = false,
  visualTransformation: VisualTransformation = VisualTransformation.None,
  keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
  supportingText: (@Composable () -> Unit)? = null,
) {
  val extColors = LocalCardinalColors.current
  val fieldBg = if (extColors.isDark) Color(0xFF121620) else Color(0xFFF1F5F9)
  val borderUnfocused = if (extColors.isDark) Color(0x3DFFFFFF) else Color(0x330F172A)
  val currentLayoutDir = LocalLayoutDirection.current
  val targetLayoutDir = if (isLtr) LayoutDirection.Ltr else currentLayoutDir
  val textStyle = LocalTextStyle.current.copy(
    color = extColors.textPrimary,
    textDirection = if (isLtr) TextDirection.Ltr else TextDirection.ContentOrRtl,
  )
  val colors = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = fieldBg,
    unfocusedContainerColor = fieldBg,
    disabledContainerColor = fieldBg.copy(alpha = 0.6f),
    errorContainerColor = fieldBg,
    focusedBorderColor = extColors.accent,
    unfocusedBorderColor = borderUnfocused,
    errorBorderColor = BannedRed,
    focusedTextColor = extColors.textPrimary,
    unfocusedTextColor = extColors.textPrimary,
    focusedLabelColor = extColors.accentText,
    unfocusedLabelColor = extColors.textSecondary,
    focusedPlaceholderColor = extColors.textSecondary.copy(alpha = 0.72f),
    unfocusedPlaceholderColor = extColors.textSecondary.copy(alpha = 0.72f),
    cursorColor = extColors.accent,
  )

  CompositionLocalProvider(LocalLayoutDirection provides targetLayoutDir) {
    OutlinedTextField(
      value = value,
      onValueChange = onValueChange,
      modifier = modifier,
      label = label,
      placeholder = placeholder,
      leadingIcon = leadingIcon,
      trailingIcon = trailingIcon,
      singleLine = singleLine,
      maxLines = maxLines,
      minLines = minLines,
      enabled = enabled,
      isError = isError,
      textStyle = textStyle,
      visualTransformation = visualTransformation,
      keyboardOptions = keyboardOptions,
      supportingText = supportingText,
      shape = RoundedCornerShape(14.dp),
      colors = colors,
    )
  }
}


