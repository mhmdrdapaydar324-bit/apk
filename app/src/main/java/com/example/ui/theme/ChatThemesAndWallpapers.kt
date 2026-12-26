package com.example.ui.theme

import android.util.LruCache
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class ChatThemeSpec(
  val key: String,
  val labelFa: String,
  val darkStart: Color,
  val darkEnd: Color,
  val lightStart: Color,
  val lightEnd: Color,
  val lightText: Color,
  val sendFab: Color,
)

object CardinalChatThemes {
  val all: List<ChatThemeSpec> = listOf(
    ChatThemeSpec(
      key = "default",
      labelFa = "بنفش کاردینال",
      darkStart = Color(0xFF7C3AED),
      darkEnd = Color(0xFF5B21B6),
      lightStart = Color(0xFFEDE9FE),
      lightEnd = Color(0xFFDDD6FE),
      lightText = Color(0xFF312E81),
      sendFab = Color(0xFF7C3AED),
    ),
    ChatThemeSpec(
      key = "ocean",
      labelFa = "اقیانوسی",
      darkStart = Color(0xFF0284C7),
      darkEnd = Color(0xFF0369A1),
      lightStart = Color(0xFFE0F2FE),
      lightEnd = Color(0xFFBAE6FD),
      lightText = Color(0xFF0C4A6E),
      sendFab = Color(0xFF0EA5E9),
    ),
    ChatThemeSpec(
      key = "emerald",
      labelFa = "زمردی",
      darkStart = Color(0xFF059669),
      darkEnd = Color(0xFF047857),
      lightStart = Color(0xFFD1FAE5),
      lightEnd = Color(0xFFA7F3D0),
      lightText = Color(0xFF064E3B),
      sendFab = Color(0xFF10B981),
    ),
    ChatThemeSpec(
      key = "rose",
      labelFa = "رز صورتی",
      darkStart = Color(0xFFDB2777),
      darkEnd = Color(0xFFBE185D),
      lightStart = Color(0xFFFCE7F3),
      lightEnd = Color(0xFFFBCFE8),
      lightText = Color(0xFF831843),
      sendFab = Color(0xFFEC4899),
    ),
    ChatThemeSpec(
      key = "amber",
      labelFa = "کهربایی",
      darkStart = Color(0xFFD97706),
      darkEnd = Color(0xFFB45309),
      lightStart = Color(0xFFFEF3C7),
      lightEnd = Color(0xFFFDE68A),
      lightText = Color(0xFF78350F),
      sendFab = Color(0xFFF59E0B),
    ),
    ChatThemeSpec(
      key = "violet",
      labelFa = "یاسی تیره",
      darkStart = Color(0xFF7C3AED),
      darkEnd = Color(0xFF4C1D95),
      lightStart = Color(0xFFF3E8FF),
      lightEnd = Color(0xFFE9D5FF),
      lightText = Color(0xFF4C1D95),
      sendFab = Color(0xFF8B5CF6),
    ),
  )

  fun forKey(key: String?): ChatThemeSpec =
    all.firstOrNull { it.key == key } ?: all.first()

  fun outgoingBrush(key: String?, isDark: Boolean): Brush {
    val spec = forKey(key)
    if (com.example.CardinalApplication.effectiveLowRam) {
      return androidx.compose.ui.graphics.SolidColor(if (isDark) spec.darkStart else spec.lightStart)
    }
    val colors = if (isDark) listOf(spec.darkStart, spec.darkEnd) else listOf(spec.lightStart, spec.lightEnd)
    return Brush.linearGradient(colors)
  }

  fun outgoingTailColor(key: String?, isDark: Boolean): Color {
    val spec = forKey(key)
    return if (isDark) spec.darkEnd else spec.lightEnd
  }

  fun outgoingTextColor(key: String?, isDark: Boolean): Color =
    if (isDark) Color(0xFFF8FAFC) else forKey(key).lightText

  fun outgoingMetaColor(key: String?, isDark: Boolean): Color =
    if (isDark) Color(0xD9FFFFFF) else forKey(key).lightText.copy(alpha = 0.78f)
}

data class WallpaperSpec(
  val key: String,
  val labelFa: String,
  val darkColors: List<Color>,
  val lightColors: List<Color>,
)

object CardinalWallpapers {
  val all: List<WallpaperSpec> = listOf(
    WallpaperSpec(
      key = "default",
      labelFa = "پیش‌فرض",
      darkColors = listOf(Color(0xFF0F172A), Color(0xFF0B1220)),
      lightColors = listOf(Color(0xFFF1F5F9), Color(0xFFE2E8F0)),
    ),
    WallpaperSpec(
      key = "doodle",
      labelFa = "دودل کلاسیک",
      darkColors = listOf(Color(0xFF0E1729), Color(0xFF132038)),
      lightColors = listOf(Color(0xFFEEF2FF), Color(0xFFE2E8F0)),
    ),
    WallpaperSpec(
      key = "ocean",
      labelFa = "اقیانوس",
      darkColors = listOf(Color(0xFF07192B), Color(0xFF0B3554), Color(0xFF082032)),
      lightColors = listOf(Color(0xFFE0F2FE), Color(0xFFBAE6FD), Color(0xFFEFF6FF)),
    ),
    WallpaperSpec(
      key = "sunset",
      labelFa = "غروب",
      darkColors = listOf(Color(0xFF1E1025), Color(0xFF421931), Color(0xFF532527)),
      lightColors = listOf(Color(0xFFFFF1F2), Color(0xFFFECDD3), Color(0xFFFFEDD5)),
    ),
    WallpaperSpec(
      key = "midnight",
      labelFa = "نیمه‌شب",
      darkColors = listOf(Color(0xFF060B18), Color(0xFF0F172A), Color(0xFF172554)),
      lightColors = listOf(Color(0xFFE2E8F0), Color(0xFFCBD5E1), Color(0xFFDBEAFE)),
    ),
    WallpaperSpec(
      key = "emerald",
      labelFa = "زمرد",
      darkColors = listOf(Color(0xFF061B17), Color(0xFF0A332A), Color(0xFF07211C)),
      lightColors = listOf(Color(0xFFECFDF5), Color(0xFFD1FAE5), Color(0xFFE6FFFA)),
    ),
    WallpaperSpec(
      key = "aurora",
      labelFa = "شفق قطبی",
      darkColors = listOf(Color(0xFF091224), Color(0xFF0F3545), Color(0xFF1B244B)),
      lightColors = listOf(Color(0xFFECFEFF), Color(0xFFE0E7FF), Color(0xFFD1FAE5)),
    ),
    WallpaperSpec(
      key = "nebula",
      labelFa = "سحابی کهکشانی",
      darkColors = listOf(Color(0xFF0E0A24), Color(0xFF28164D), Color(0xFF3F133D)),
      lightColors = listOf(Color(0xFFF5F3FF), Color(0xFFEDE9FE), Color(0xFFFCE7F3)),
    ),
    WallpaperSpec(
      key = "sakura",
      labelFa = "شکوفه گیلاس",
      darkColors = listOf(Color(0xFF221320), Color(0xFF3D1E34), Color(0xFF271729)),
      lightColors = listOf(Color(0xFFFFF1F2), Color(0xFFFCE7F3), Color(0xFFFFE4E6)),
    ),
  )

  fun forKey(key: String?): WallpaperSpec =
    all.firstOrNull { it.key == key } ?: all.first()
}

private val wallpaperPatternCache = LruCache<String, ImageBitmap>(1)

fun clearWallpaperPatternCache() {
  wallpaperPatternCache.evictAll()
}

private fun isPatternedWallpaper(key: String): Boolean =
  when (key) {
    "doodle", "aurora", "nebula", "sakura", "ocean", "sunset", "emerald", "midnight" -> true
    else -> false
  }

private fun getOrRenderWallpaperPattern(
  spec: WallpaperSpec,
  isDark: Boolean,
  widthPx: Int,
  heightPx: Int,
  bakeBackground: Boolean,
): ImageBitmap {
  val key = spec.key
  val cacheKey = "${key}_${isDark}_${widthPx}x${heightPx}_$bakeBackground"
  wallpaperPatternCache.get(cacheKey)?.let { return it }

  val bitmap =
    if (bakeBackground) ImageBitmap(widthPx, heightPx, ImageBitmapConfig.Rgb565)
    else ImageBitmap(widthPx, heightPx)
  val canvas = Canvas(bitmap)
  val drawScope = CanvasDrawScope()
  val w = widthPx.toFloat()
  val h = heightPx.toFloat()
  val accentAlpha = if (isDark) 0.08f else 0.14f

  drawScope.draw(
    density = Density(1f),
    layoutDirection = LayoutDirection.Ltr,
    canvas = canvas,
    size = Size(w, h),
  ) {
    if (bakeBackground) {
      val colors = if (isDark) spec.darkColors else spec.lightColors
      drawRect(brush = Brush.verticalGradient(colors))
    }
    when (key) {
      "doodle" -> {
        val tint =
          if (isDark) Color(0xFF93C5FD).copy(alpha = 0.06f)
          else Color(0xFF475569).copy(alpha = 0.08f)
        val stepX = 92f
        val stepY = 92f
        val stroke2 = Stroke(2f)
        val doodlePath = Path()
        val cTop = cos(-PI / 2).toFloat()
        val sTop = sin(-PI / 2).toFloat()
        val cRight = cos(PI / 6).toFloat()
        val sRight = sin(PI / 6).toFloat()
        val cLeft = cos(5 * PI / 6).toFloat()
        val sLeft = sin(5 * PI / 6).toFloat()
        var row = 0
        var y = 24f
        while (y < h + stepY) {
          var x = if (row % 2 == 0) 18f else 64f
          while (x < w + stepX) {
            when ((row + (x / stepX).toInt()) % 3) {
              0 -> doodlePath.addOval(Rect(x - 9f, y - 9f, x + 9f, y + 9f))
              1 -> {
                doodlePath.moveTo(x - 8f, y - 6f)
                doodlePath.lineTo(x + 8f, y + 6f)
              }
              else -> {
                val r = 10f
                doodlePath.moveTo(x + r * cTop, y + r * sTop)
                doodlePath.lineTo(x + r * cRight, y + r * sRight)
                doodlePath.lineTo(x + r * cLeft, y + r * sLeft)
                doodlePath.close()
              }
            }
            x += stepX
          }
          y += stepY
          row++
        }
        drawPath(path = doodlePath, color = tint, style = stroke2)
      }
      "aurora" -> {
        val c1 = Offset(w * 0.2f, h * 0.22f)
        val r1 = w * 0.7f
        val b1 = Brush.radialGradient(
          listOf(Color(0xFF2DD4BF).copy(alpha = accentAlpha * 1.4f), Color.Transparent),
          center = c1,
          radius = r1.coerceAtLeast(1f),
        )
        val c2 = Offset(w * 0.85f, h * 0.65f)
        val r2 = w * 0.75f
        val b2 = Brush.radialGradient(
          listOf(Color(0xFF818CF8).copy(alpha = accentAlpha * 1.2f), Color.Transparent),
          center = c2,
          radius = r2.coerceAtLeast(1f),
        )
        drawCircle(brush = b1, radius = r1, center = c1)
        drawCircle(brush = b2, radius = r2, center = c2)
      }
      "nebula" -> {
        val c1 = Offset(w * 0.25f, h * 0.30f)
        val r1 = w * 0.8f
        val b1 = Brush.radialGradient(
          listOf(Color(0xFFA855F7).copy(alpha = if (isDark) 0.20f else 0.16f), Color.Transparent),
          center = c1,
          radius = r1.coerceAtLeast(1f),
        )
        val c2 = Offset(w * 0.82f, h * 0.74f)
        val r2 = w * 0.72f
        val b2 = Brush.radialGradient(
          listOf(Color(0xFFEC4899).copy(alpha = if (isDark) 0.16f else 0.14f), Color.Transparent),
          center = c2,
          radius = r2.coerceAtLeast(1f),
        )
        val starTint = if (isDark) Color.White.copy(alpha = 0.28f) else Color(0xFF7C3AED).copy(alpha = 0.18f)
        val starCoords = listOf(
          0.12f to 0.11f, 0.38f to 0.08f, 0.76f to 0.14f, 0.89f to 0.28f,
          0.18f to 0.44f, 0.64f to 0.37f, 0.51f to 0.62f, 0.14f to 0.77f,
          0.84f to 0.56f, 0.73f to 0.86f, 0.34f to 0.89f,
        )
        drawCircle(brush = b1, radius = r1, center = c1)
        drawCircle(brush = b2, radius = r2, center = c2)
        starCoords.forEachIndexed { idx, (fx, fy) ->
          drawCircle(color = starTint, radius = if (idx % 3 == 0) 3.2f else 2f, center = Offset(w * fx, h * fy))
        }
      }
      "sakura" -> {
        val petalTint = if (isDark) Color(0xFFF9A8D4).copy(alpha = 0.12f) else Color(0xFFF472B6).copy(alpha = 0.22f)
        val petalTint2 = petalTint.copy(alpha = petalTint.alpha * 0.7f)
        val petalCoords = listOf(
          0.15f to 0.12f, 0.82f to 0.18f, 0.32f to 0.34f, 0.71f to 0.42f,
          0.12f to 0.58f, 0.88f to 0.68f, 0.48f to 0.79f, 0.22f to 0.88f,
          0.66f to 0.92f,
        )
        petalCoords.forEachIndexed { i, (fx, fy) ->
          val r = if (i % 2 == 0) 11f else 8f
          val p1 = Offset(w * fx, h * fy)
          val p2 = Offset(w * fx + r * 0.8f, h * fy - r * 0.4f)
          drawCircle(color = petalTint, radius = r, center = p1)
          drawCircle(color = petalTint2, radius = r * 0.75f, center = p2)
        }
      }
      "ocean" -> {
        val c = Offset(w * 0.78f, h * 0.18f)
        val r = w * 0.65f
        val b = Brush.radialGradient(
          listOf(Color(0xFF38BDF8).copy(alpha = accentAlpha), Color.Transparent),
          center = c,
          radius = r.coerceAtLeast(1f),
        )
        drawCircle(brush = b, radius = r, center = c)
      }
      "sunset" -> {
        val c = Offset(w * 0.5f, h * 0.2f)
        val r = w * 0.7f
        val b = Brush.radialGradient(
          listOf(Color(0xFFFB923C).copy(alpha = accentAlpha * 1.2f), Color.Transparent),
          center = c,
          radius = r.coerceAtLeast(1f),
        )
        drawCircle(brush = b, radius = r, center = c)
      }
      "emerald" -> {
        val c = Offset(w * 0.25f, h * 0.75f)
        val r = w * 0.7f
        val b = Brush.radialGradient(
          listOf(Color(0xFF34D399).copy(alpha = accentAlpha), Color.Transparent),
          center = c,
          radius = r.coerceAtLeast(1f),
        )
        drawCircle(brush = b, radius = r, center = c)
      }
      "midnight" -> {
        val dot = if (isDark) Color(0xFF60A5FA).copy(alpha = 0.18f) else Color(0xFF334155).copy(alpha = 0.10f)
        val dotCoords = listOf(0.2f to 0.16f, 0.72f to 0.11f, 0.86f to 0.41f, 0.14f to 0.62f, 0.58f to 0.81f)
        dotCoords.forEach { (fx, fy) -> drawCircle(dot, 2.5f, Offset(w * fx, h * fy)) }
      }
    }
  }

  wallpaperPatternCache.put(cacheKey, bitmap)
  return bitmap
}

@Composable
fun ChatWallpaperBackground(
  wallpaperKey: String,
  isDark: Boolean,
  modifier: Modifier = Modifier,
) {
  val spec = remember(wallpaperKey) { CardinalWallpapers.forKey(wallpaperKey) }
  val ultraLite = com.example.CardinalApplication.effectiveUltraLowEnd

  if (ultraLite) {
    val flatColor = if (isDark) spec.darkColors.first() else spec.lightColors.first()
    Box(
      modifier = modifier
        .fillMaxSize()
        .background(flatColor),
    )
    return
  }

  val lowRam = com.example.CardinalApplication.effectiveLowRam
  if (lowRam && isPatternedWallpaper(spec.key)) {
    Spacer(
      modifier =
        modifier.fillMaxSize().drawWithCache {
          val w = size.width.roundToInt().coerceAtLeast(1)
          val h = size.height.roundToInt().coerceAtLeast(1)
          val scale = minOf(0.35f, 320f / w, 712f / h)
          val bw = (w * scale).roundToInt().coerceAtLeast(1)
          val bh = (h * scale).roundToInt().coerceAtLeast(1)
          val bakedBitmap =
            getOrRenderWallpaperPattern(spec, isDark, bw, bh, bakeBackground = true)
          val dstSize = IntSize(w, h)
          onDrawBehind {
            drawImage(image = bakedBitmap, dstSize = dstSize)
          }
        }
    )
    return
  }

  val bgBrush =
    remember(wallpaperKey, isDark) {
      val colors = if (isDark) spec.darkColors else spec.lightColors
      Brush.verticalGradient(colors)
    }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(bgBrush),
  ) {
    if (isPatternedWallpaper(spec.key)) {
      Spacer(
        modifier =
          Modifier.fillMaxSize().drawWithCache {
            val w = size.width.roundToInt().coerceAtLeast(1)
            val h = size.height.roundToInt().coerceAtLeast(1)
            val scale = minOf(0.5f, 480f / w, 1066f / h)
            val bw = (w * scale).roundToInt().coerceAtLeast(1)
            val bh = (h * scale).roundToInt().coerceAtLeast(1)
            val patternBitmap =
              getOrRenderWallpaperPattern(spec, isDark, bw, bh, bakeBackground = false)
            val dstSize = IntSize(w, h)
            onDrawBehind {
              drawImage(image = patternBitmap, dstSize = dstSize)
            }
          }
      )
    }
  }
}
