package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.ColorMatrix as AndroidColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.media.ExifInterface
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class PhotoEditorTool(val label: String) {
  CROP("برش"),
  DRAW("نقاشی"),
  FILTER("رنگ و فیلتر"),
}

private enum class PhotoFilterPreset(val label: String, val matrixValues: FloatArray?) {
  ORIGINAL("اصلی", null),
  BRIGHT(
    "روشن",
    floatArrayOf(
      1.12f, 0f, 0f, 0f, 18f,
      0f, 1.12f, 0f, 0f, 18f,
      0f, 0f, 1.12f, 0f, 18f,
      0f, 0f, 0f, 1f, 0f,
    ),
  ),
  WARM(
    "گرم",
    floatArrayOf(
      1.15f, 0f, 0f, 0f, 10f,
      0f, 1.03f, 0f, 0f, 4f,
      0f, 0f, 0.88f, 0f, -8f,
      0f, 0f, 0f, 1f, 0f,
    ),
  ),
  COOL(
    "سرد",
    floatArrayOf(
      0.92f, 0f, 0f, 0f, -6f,
      0f, 1.02f, 0f, 0f, 4f,
      0f, 0f, 1.16f, 0f, 12f,
      0f, 0f, 0f, 1f, 0f,
    ),
  ),
  CONTRAST(
    "کنتراست",
    floatArrayOf(
      1.3f, 0f, 0f, 0f, -28f,
      0f, 1.3f, 0f, 0f, -28f,
      0f, 0f, 1.3f, 0f, -28f,
      0f, 0f, 0f, 1f, 0f,
    ),
  ),
  BW(
    "سیاه‌سفید",
    floatArrayOf(
      0.33f, 0.59f, 0.11f, 0f, 0f,
      0.33f, 0.59f, 0.11f, 0f, 0f,
      0.33f, 0.59f, 0.11f, 0f, 0f,
      0f, 0f, 0f, 1f, 0f,
    ),
  ),
}

private data class NormalizedStroke(
  val points: List<Offset>, // Normalized 0f..1f inside displayed rotated bitmap
  val color: Color,
  val widthFraction: Float,
)

private enum class CropDragTarget { NONE, TL, TR, BL, BR, MOVE }

private val EDITOR_PALETTE =
  listOf(
    Color(0xFFFFFFFF),
    Color(0xFF000000),
    Color(0xFFEF4444),
    Color(0xFFF97316),
    Color(0xFFFACC15),
    Color(0xFF22C55E),
    Color(0xFF38BDF8),
    Color(0xFF3B82F6),
    Color(0xFFA855F7),
    Color(0xFFEC4899),
  )

private val BRUSH_WIDTH_OPTIONS =
  listOf(
    "نازک" to 0.008f,
    "متوسط" to 0.016f,
    "ضخیم" to 0.030f,
  )

@Composable
fun CardinalPhotoEditorDialog(
  imageUri: Uri,
  saveButtonLabel: String = "ذخیره",
  onDismiss: () -> Unit,
  onSaveEdited: (Uri) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val density = LocalDensity.current

  var loadedBitmap by remember(imageUri) { mutableStateOf<Bitmap?>(null) }
  var isLoading by remember(imageUri) { mutableStateOf(true) }
  var loadError by remember(imageUri) { mutableStateOf(false) }
  var isSaving by remember { mutableStateOf(false) }

  var rotationDegrees by remember(imageUri) { mutableIntStateOf(0) }
  var activeTool by remember { mutableStateOf(PhotoEditorTool.CROP) }
  var selectedFilter by remember { mutableStateOf(PhotoFilterPreset.ORIGINAL) }

  // Normalized crop rectangle in rotated bitmap coordinates (0f..1f)
  var cropLeft by remember(imageUri) { mutableFloatStateOf(0f) }
  var cropTop by remember(imageUri) { mutableFloatStateOf(0f) }
  var cropRight by remember(imageUri) { mutableFloatStateOf(1f) }
  var cropBottom by remember(imageUri) { mutableFloatStateOf(1f) }

  // Drawing state (normalized coordinates in rotated bitmap space)
  val strokes = remember(imageUri) { mutableStateListOf<NormalizedStroke>() }
  val activeStrokePoints = remember(imageUri) { mutableStateListOf<Offset>() }
  val strokePath = remember { Path() }
  var selectedBrushColor by remember { mutableStateOf(EDITOR_PALETTE[2]) }
  var selectedBrushWidth by remember { mutableFloatStateOf(BRUSH_WIDTH_OPTIONS[1].second) }
  var rotatedBitmap by remember(imageUri) { mutableStateOf<Bitmap?>(null) }
  val latestIsSaving by rememberUpdatedState(isSaving)

  LaunchedEffect(imageUri) {
    isLoading = true
    loadError = false
    val decoded = withContext(Dispatchers.IO) { decodeSampledBitmap(context, imageUri, 1600) }
    loadedBitmap = decoded
    loadError = decoded == null
    isLoading = false
  }

  LaunchedEffect(loadedBitmap, rotationDegrees) {
    val src = loadedBitmap
    if (src == null) {
      rotatedBitmap = null
      return@LaunchedEffect
    }
    val prev = rotatedBitmap
    val next =
      if (rotationDegrees % 360 == 0) {
        src
      } else {
        withContext(Dispatchers.Default) {
          val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
          runCatching { Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true) }
            .getOrDefault(src)
        }
      }
    rotatedBitmap = next
    if (prev != null && prev !== src && prev !== next && !prev.isRecycled && !latestIsSaving) {
      kotlinx.coroutines.delay(200L)
      if (!prev.isRecycled && rotatedBitmap !== prev && !latestIsSaving) {
        prev.recycle()
      }
    }
  }

  DisposableEffect(imageUri) {
    onDispose {
      if (!latestIsSaving) {
        rotatedBitmap = null
        loadedBitmap = null
      }
    }
  }

  val displayImage: ImageBitmap? =
    remember(rotatedBitmap) { rotatedBitmap?.takeIf { !it.isRecycled }?.asImageBitmap() }

  val applyAspectCrop: (Float?) -> Unit = { targetRatio ->
    val bmp = rotatedBitmap
    if (bmp == null || targetRatio == null) {
      cropLeft = 0f
      cropTop = 0f
      cropRight = 1f
      cropBottom = 1f
    } else {
      val imgRatio = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)
      if (imgRatio > targetRatio) {
        val fracW = (targetRatio / imgRatio).coerceIn(0.2f, 1f)
        val margin = (1f - fracW) / 2f
        cropLeft = margin
        cropTop = 0f
        cropRight = 1f - margin
        cropBottom = 1f
      } else {
        val fracH = (imgRatio / targetRatio).coerceIn(0.2f, 1f)
        val margin = (1f - fracH) / 2f
        cropLeft = 0f
        cropTop = margin
        cropRight = 1f
        cropBottom = 1f - margin
      }
    }
  }

  Dialog(
    onDismissRequest = { if (!isSaving) onDismiss() },
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .background(Color(0xFF0B0F17))
          .systemBarsPadding()
          .testTag("photo_editor_dialog"),
    ) {
      // Top Action Bar
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .background(Color(0xFF0F172A))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onDismiss,
          enabled = !isSaving,
          modifier = Modifier.testTag("photo_editor_close_btn"),
        ) {
          Icon(Icons.Default.Close, contentDescription = "بستن", tint = Color.White)
        }
        Text(
          text = "ویرایش تصویر",
          color = Color.White,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
        )
        if (activeTool == PhotoEditorTool.DRAW && strokes.isNotEmpty()) {
          IconButton(
            onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) },
            modifier = Modifier.testTag("photo_editor_undo_btn"),
          ) {
            Icon(
              Icons.AutoMirrored.Rounded.Undo,
              contentDescription = "بازگردانی",
              tint = Color.White,
            )
          }
          IconButton(
            onClick = { strokes.clear() },
            modifier = Modifier.testTag("photo_editor_clear_draw_btn"),
          ) {
            Icon(
              Icons.Rounded.DeleteOutline,
              contentDescription = "پاک کردن نقاشی",
              tint = Color(0xFFFCA5A5),
            )
          }
        }
        IconButton(
          onClick = {
            rotationDegrees = (rotationDegrees + 90) % 360
            // Reset crop & strokes when orientation flips so they stay aligned cleanly
            cropLeft = 0f
            cropTop = 0f
            cropRight = 1f
            cropBottom = 1f
            strokes.clear()
          },
          enabled = rotatedBitmap != null && !isSaving,
          modifier = Modifier.testTag("photo_editor_rotate_btn"),
        ) {
          Icon(
            Icons.AutoMirrored.Rounded.RotateRight,
            contentDescription = "چرخش ۹۰ درجه",
            tint = Color.White,
          )
        }
        Spacer(Modifier.width(4.dp))
        Button(
          onClick = {
            val baseBmp = rotatedBitmap ?: return@Button
            if (isSaving) return@Button
            isSaving = true
            val snapshotStrokes = strokes.toList()
            val cL = cropLeft
            val cT = cropTop
            val cR = cropRight
            val cB = cropBottom
            val filter = selectedFilter
            scope.launch {
              val savedUri =
                withContext(Dispatchers.IO) {
                  saveEditedBitmapToUri(
                    context = context,
                    source = baseBmp,
                    strokes = snapshotStrokes,
                    filter = filter,
                    cropLeft = cL,
                    cropTop = cT,
                    cropRight = cR,
                    cropBottom = cB,
                  )
                }
              isSaving = false
              if (savedUri != null) {
                onSaveEdited(savedUri)
              } else {
                Toast.makeText(context, "ذخیره تصویر ویرایش‌شده ناموفق بود.", Toast.LENGTH_SHORT).show()
              }
            }
          },
          enabled = rotatedBitmap != null && !isSaving,
          shape = RoundedCornerShape(10.dp),
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2AABEE)),
          modifier = Modifier.heightIn(min = 48.dp).testTag("photo_editor_save_btn"),
        ) {
          if (isSaving) {
            CircularProgressIndicator(
              color = Color.White,
              strokeWidth = 2.dp,
              modifier = Modifier.size(18.dp),
            )
          } else {
            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(saveButtonLabel, fontWeight = FontWeight.Bold)
          }
        }
      }

      // Main Image Canvas Area
      BoxWithConstraints(
        modifier =
          Modifier.weight(1f)
            .fillMaxWidth()
            .padding(16.dp),
        contentAlignment = Alignment.Center,
      ) {
        when {
          isLoading -> {
            CircularProgressIndicator(color = Color(0xFF2AABEE))
          }
          loadError || displayImage == null || rotatedBitmap == null -> {
            Text(
              text = "بارگذاری تصویر امکان‌پذیر نشد.",
              color = Color.White.copy(alpha = 0.8f),
              style = MaterialTheme.typography.bodyMedium,
            )
          }
          else -> {
            val containerW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val containerH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val imgW = displayImage.width.toFloat().coerceAtLeast(1f)
            val imgH = displayImage.height.toFloat().coerceAtLeast(1f)
            val fitScale = min(containerW / imgW, containerH / imgH)
            val drawW = imgW * fitScale
            val drawH = imgH * fitScale
            val drawLeft = (containerW - drawW) / 2f
            val drawTop = (containerH - drawH) / 2f
            val handleHitPx = with(density) { 36.dp.toPx() }
            val composeColorFilter =
              remember(selectedFilter) {
                selectedFilter.matrixValues?.let { ColorFilter.colorMatrix(ColorMatrix(it)) }
              }

            var dragTarget by remember { mutableStateOf(CropDragTarget.NONE) }

            Canvas(
              modifier =
                Modifier.fillMaxSize()
                  .pointerInput(activeTool, drawLeft, drawTop, drawW, drawH) {
                    if (activeTool == PhotoEditorTool.DRAW) {
                      detectDragGestures(
                        onDragStart = { start ->
                          val nx = ((start.x - drawLeft) / drawW).coerceIn(0f, 1f)
                          val ny = ((start.y - drawTop) / drawH).coerceIn(0f, 1f)
                          activeStrokePoints.clear()
                          activeStrokePoints.add(Offset(nx, ny))
                        },
                        onDrag = { change, _ ->
                          change.consume()
                          val nx = ((change.position.x - drawLeft) / drawW).coerceIn(0f, 1f)
                          val ny = ((change.position.y - drawTop) / drawH).coerceIn(0f, 1f)
                          activeStrokePoints.add(Offset(nx, ny))
                        },
                        onDragEnd = {
                          if (activeStrokePoints.size >= 2) {
                            strokes.add(
                              NormalizedStroke(
                                points = activeStrokePoints.toList(),
                                color = selectedBrushColor,
                                widthFraction = selectedBrushWidth,
                              )
                            )
                          }
                          activeStrokePoints.clear()
                        },
                        onDragCancel = {
                          activeStrokePoints.clear()
                        },
                      )
                    } else if (activeTool == PhotoEditorTool.CROP) {
                      detectDragGestures(
                        onDragStart = { pos ->
                          val tl = Offset(drawLeft + cropLeft * drawW, drawTop + cropTop * drawH)
                          val tr = Offset(drawLeft + cropRight * drawW, drawTop + cropTop * drawH)
                          val bl = Offset(drawLeft + cropLeft * drawW, drawTop + cropBottom * drawH)
                          val br = Offset(drawLeft + cropRight * drawW, drawTop + cropBottom * drawH)
                          dragTarget =
                            when {
                              hypot(pos.x - tl.x, pos.y - tl.y) <= handleHitPx -> CropDragTarget.TL
                              hypot(pos.x - tr.x, pos.y - tr.y) <= handleHitPx -> CropDragTarget.TR
                              hypot(pos.x - bl.x, pos.y - bl.y) <= handleHitPx -> CropDragTarget.BL
                              hypot(pos.x - br.x, pos.y - br.y) <= handleHitPx -> CropDragTarget.BR
                              pos.x in tl.x..tr.x && pos.y in tl.y..bl.y -> CropDragTarget.MOVE
                              else -> CropDragTarget.NONE
                            }
                        },
                        onDrag = { change, dragAmount ->
                          change.consume()
                          val dx = dragAmount.x / drawW
                          val dy = dragAmount.y / drawH
                          val minSize = 0.12f
                          when (dragTarget) {
                            CropDragTarget.TL -> {
                              cropLeft = (cropLeft + dx).coerceIn(0f, cropRight - minSize)
                              cropTop = (cropTop + dy).coerceIn(0f, cropBottom - minSize)
                            }
                            CropDragTarget.TR -> {
                              cropRight = (cropRight + dx).coerceIn(cropLeft + minSize, 1f)
                              cropTop = (cropTop + dy).coerceIn(0f, cropBottom - minSize)
                            }
                            CropDragTarget.BL -> {
                              cropLeft = (cropLeft + dx).coerceIn(0f, cropRight - minSize)
                              cropBottom = (cropBottom + dy).coerceIn(cropTop + minSize, 1f)
                            }
                            CropDragTarget.BR -> {
                              cropRight = (cropRight + dx).coerceIn(cropLeft + minSize, 1f)
                              cropBottom = (cropBottom + dy).coerceIn(cropTop + minSize, 1f)
                            }
                            CropDragTarget.MOVE -> {
                              val cw = cropRight - cropLeft
                              val ch = cropBottom - cropTop
                              val nl = (cropLeft + dx).coerceIn(0f, 1f - cw)
                              val nt = (cropTop + dy).coerceIn(0f, 1f - ch)
                              cropLeft = nl
                              cropTop = nt
                              cropRight = nl + cw
                              cropBottom = nt + ch
                            }
                            CropDragTarget.NONE -> Unit
                          }
                        },
                        onDragEnd = { dragTarget = CropDragTarget.NONE },
                        onDragCancel = { dragTarget = CropDragTarget.NONE },
                      )
                    }
                  },
            ) {
              // 1) Draw rotated + filtered image
              drawImage(
                image = displayImage,
                dstOffset = IntOffset(drawLeft.roundToInt(), drawTop.roundToInt()),
                dstSize = IntSize(drawW.roundToInt(), drawH.roundToInt()),
                colorFilter = composeColorFilter,
              )

              // 2) Draw committed & active strokes
              val minDim = min(drawW, drawH)
              fun renderStroke(pts: List<Offset>, color: Color, widthFrac: Float) {
                if (pts.size < 2) return
                strokePath.reset()
                strokePath.moveTo(drawLeft + pts[0].x * drawW, drawTop + pts[0].y * drawH)
                for (i in 1 until pts.size) {
                  strokePath.lineTo(drawLeft + pts[i].x * drawW, drawTop + pts[i].y * drawH)
                }
                drawPath(
                  path = strokePath,
                  color = color,
                  style =
                    Stroke(
                      width = (minDim * widthFrac).coerceAtLeast(3f),
                      cap = StrokeCap.Round,
                      join = StrokeJoin.Round,
                    ),
                )
              }
              strokes.forEach { st -> renderStroke(st.points, st.color, st.widthFraction) }
              if (activeStrokePoints.size >= 2) {
                renderStroke(activeStrokePoints, selectedBrushColor, selectedBrushWidth)
              }

              // 3) Draw crop overlay & corner handles
              val cl = drawLeft + cropLeft * drawW
              val ct = drawTop + cropTop * drawH
              val cr = drawLeft + cropRight * drawW
              val cb = drawTop + cropBottom * drawH
              val dimColor = Color.Black.copy(alpha = 0.56f)
              if (activeTool == PhotoEditorTool.CROP || cropLeft > 0.005f || cropTop > 0.005f || cropRight < 0.995f || cropBottom < 0.995f) {
                // Dim outside crop area
                drawRect(dimColor, Offset(drawLeft, drawTop), Size(drawW, (ct - drawTop).coerceAtLeast(0f)))
                drawRect(dimColor, Offset(drawLeft, cb), Size(drawW, (drawTop + drawH - cb).coerceAtLeast(0f)))
                drawRect(dimColor, Offset(drawLeft, ct), Size((cl - drawLeft).coerceAtLeast(0f), (cb - ct).coerceAtLeast(0f)))
                drawRect(dimColor, Offset(cr, ct), Size((drawLeft + drawW - cr).coerceAtLeast(0f), (cb - ct).coerceAtLeast(0f)))
                drawRect(
                  color = Color.White,
                  topLeft = Offset(cl, ct),
                  size = Size((cr - cl).coerceAtLeast(1f), (cb - ct).coerceAtLeast(1f)),
                  style = Stroke(width = 2.5f),
                )
                if (activeTool == PhotoEditorTool.CROP) {
                  // Rule-of-thirds grid lines
                  val thirdW = (cr - cl) / 3f
                  val thirdH = (cb - ct) / 3f
                  val gridColor = Color.White.copy(alpha = 0.35f)
                  drawLine(gridColor, Offset(cl + thirdW, ct), Offset(cl + thirdW, cb), 1.2f)
                  drawLine(gridColor, Offset(cl + 2 * thirdW, ct), Offset(cl + 2 * thirdW, cb), 1.2f)
                  drawLine(gridColor, Offset(cl, ct + thirdH), Offset(cr, ct + thirdH), 1.2f)
                  drawLine(gridColor, Offset(cl, ct + 2 * thirdH), Offset(cr, ct + 2 * thirdH), 1.2f)

                  // Corner handles
                  val hLen = 26f.coerceAtMost(min(abs(cr - cl), abs(cb - ct)) / 3f)
                  val hStroke = 6f
                  drawLine(Color.White, Offset(cl, ct), Offset(cl + hLen, ct), hStroke, StrokeCap.Round)
                  drawLine(Color.White, Offset(cl, ct), Offset(cl, ct + hLen), hStroke, StrokeCap.Round)
                  drawLine(Color.White, Offset(cr, ct), Offset(cr - hLen, ct), hStroke, StrokeCap.Round)
                  drawLine(Color.White, Offset(cr, ct), Offset(cr, ct + hLen), hStroke, StrokeCap.Round)
                  drawLine(Color.White, Offset(cl, cb), Offset(cl + hLen, cb), hStroke, StrokeCap.Round)
                  drawLine(Color.White, Offset(cl, cb), Offset(cl, cb - hLen), hStroke, StrokeCap.Round)
                  drawLine(Color.White, Offset(cr, cb), Offset(cr - hLen, cb), hStroke, StrokeCap.Round)
                  drawLine(Color.White, Offset(cr, cb), Offset(cr, cb - hLen), hStroke, StrokeCap.Round)
                }
              }
            }
          }
        }
      }

      // Tool-specific controls bar
      Surface(
        color = Color(0xFF0F172A),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          when (activeTool) {
            PhotoEditorTool.CROP -> {
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                listOf(
                    "آزاد" to null,
                    "۱:۱" to 1f,
                    "۴:۳" to (4f / 3f),
                    "۳:۴" to (3f / 4f),
                    "۱۶:۹" to (16f / 9f),
                  )
                  .forEach { (label, ratio) ->
                    FilterChip(
                      selected = false,
                      onClick = { applyAspectCrop(ratio) },
                      label = { Text(label, color = Color.White, fontSize = 12.sp) },
                      colors =
                        FilterChipDefaults.filterChipColors(
                          containerColor = Color.White.copy(alpha = 0.12f),
                        ),
                      border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.2f)),
                    )
                  }
              }
            }
            PhotoEditorTool.DRAW -> {
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                EDITOR_PALETTE.forEach { swatchColor ->
                  val isSelected = selectedBrushColor == swatchColor
                  Box(
                    modifier =
                      Modifier.minimumInteractiveComponentSize()
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(swatchColor)
                        .border(
                          width = if (isSelected) 3.dp else 1.dp,
                          color = if (isSelected) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.4f),
                          shape = CircleShape,
                        )
                        .clickable { selectedBrushColor = swatchColor },
                  )
                }
              }
              Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                BRUSH_WIDTH_OPTIONS.forEach { (label, frac) ->
                  val selected = selectedBrushWidth == frac
                  FilterChip(
                    selected = selected,
                    onClick = { selectedBrushWidth = frac },
                    label = { Text(label, fontSize = 12.sp) },
                    colors =
                      FilterChipDefaults.filterChipColors(
                        containerColor = Color.White.copy(alpha = 0.10f),
                        labelColor = Color.White,
                        selectedContainerColor = Color(0xFF2AABEE),
                        selectedLabelColor = Color.White,
                      ),
                  )
                }
              }
            }
            PhotoEditorTool.FILTER -> {
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                PhotoFilterPreset.entries.forEach { preset ->
                  val selected = selectedFilter == preset
                  FilterChip(
                    selected = selected,
                    onClick = { selectedFilter = preset },
                    label = { Text(preset.label, fontSize = 12.sp) },
                    colors =
                      FilterChipDefaults.filterChipColors(
                        containerColor = Color.White.copy(alpha = 0.10f),
                        labelColor = Color.White,
                        selectedContainerColor = Color(0xFF2AABEE),
                        selectedLabelColor = Color.White,
                      ),
                  )
                }
              }
            }
          }

          // Bottom Tool Switcher
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
          ) {
            listOf(
                Triple(PhotoEditorTool.CROP, Icons.Rounded.Crop, "photo_editor_tool_crop"),
                Triple(PhotoEditorTool.DRAW, Icons.Rounded.Brush, "photo_editor_tool_draw"),
                Triple(PhotoEditorTool.FILTER, Icons.Rounded.AutoFixHigh, "photo_editor_tool_filter"),
              )
              .forEach { (tool, icon, tag) ->
                val isSelected = activeTool == tool
                val tint = if (isSelected) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.72f)
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  modifier =
                    Modifier.minimumInteractiveComponentSize()
                      .clip(RoundedCornerShape(10.dp))
                      .clickable { activeTool = tool }
                      .padding(horizontal = 18.dp, vertical = 6.dp)
                      .testTag(tag),
                ) {
                  Icon(icon, contentDescription = tool.label, tint = tint, modifier = Modifier.size(22.dp))
                  Spacer(Modifier.height(2.dp))
                  Text(
                    text = tool.label,
                    color = tint,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                  )
                }
              }
          }
        }
      }
    }
  }
}

private fun decodeSampledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? =
  runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { stream ->
      BitmapFactory.decodeStream(stream, null, bounds)
    }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sampleSize = 1
    while (bounds.outWidth / sampleSize > maxDim * 2 || bounds.outHeight / sampleSize > maxDim * 2) {
      sampleSize *= 2
    }
    val opts =
      BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }
    val decoded =
      context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, opts)
      } ?: return null

    val exifRotation =
      runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
          val exif = ExifInterface(stream)
          when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
          }
        } ?: 0f
      }.getOrDefault(0f)

    var oriented: Bitmap = decoded
    try {
      if (exifRotation != 0f) {
        val m = Matrix().apply { postRotate(exifRotation) }
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true)
        if (rotated !== decoded) decoded.recycle()
        oriented = rotated
      }

      val longest = maxOf(oriented.width, oriented.height)
      if (longest > maxDim) {
        val ratio = maxDim.toFloat() / longest.toFloat()
        val scaledW = (oriented.width * ratio).roundToInt().coerceAtLeast(1)
        val scaledH = (oriented.height * ratio).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(oriented, scaledW, scaledH, true)
        if (scaled !== oriented) oriented.recycle()
        scaled
      } else {
        oriented
      }
    } catch (t: Throwable) {
      if (!oriented.isRecycled) oriented.recycle()
      if (decoded !== oriented && !decoded.isRecycled) decoded.recycle()
      throw t
    }
  }.getOrNull()

private fun saveEditedBitmapToUri(
  context: Context,
  source: Bitmap,
  strokes: List<NormalizedStroke>,
  filter: PhotoFilterPreset,
  cropLeft: Float,
  cropTop: Float,
  cropRight: Float,
  cropBottom: Float,
): Uri? =
  runCatching {
    val w = source.width
    val h = source.height
    val working = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    var finalBmp: Bitmap = working
    try {
      val canvas = AndroidCanvas(working)

      val imgPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG)
      filter.matrixValues?.let { vals ->
        imgPaint.colorFilter = ColorMatrixColorFilter(AndroidColorMatrix(vals))
      }
      canvas.drawBitmap(source, 0f, 0f, imgPaint)

      // Render freehand strokes in pixel coordinates
      val minDim = min(w, h).toFloat()
      val strokePaint =
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
          style = AndroidPaint.Style.STROKE
          strokeCap = AndroidPaint.Cap.ROUND
          strokeJoin = AndroidPaint.Join.ROUND
        }
      strokes.forEach { st ->
        if (st.points.size >= 2) {
          strokePaint.color = st.color.toArgb()
          strokePaint.strokeWidth = (minDim * st.widthFraction).coerceAtLeast(3f)
          val path = AndroidPath()
          path.moveTo(st.points[0].x * w, st.points[0].y * h)
          for (i in 1 until st.points.size) {
            path.lineTo(st.points[i].x * w, st.points[i].y * h)
          }
          canvas.drawPath(path, strokePaint)
        }
      }

      // Apply crop rectangle
      val x = (cropLeft * w).roundToInt().coerceIn(0, w - 1)
      val y = (cropTop * h).roundToInt().coerceIn(0, h - 1)
      val cw = ((cropRight - cropLeft) * w).roundToInt().coerceIn(1, w - x)
      val ch = ((cropBottom - cropTop) * h).roundToInt().coerceIn(1, h - y)
      if (!(x == 0 && y == 0 && cw == w && ch == h)) {
        val cropped = Bitmap.createBitmap(working, x, y, cw, ch)
        if (cropped !== working) working.recycle()
        finalBmp = cropped
      }

      val dir = File(context.cacheDir, "cardinal_temp").apply { mkdirs() }
      val outFile = File(dir, "edited_${System.currentTimeMillis()}.jpg")
      FileOutputStream(outFile).use { out ->
        finalBmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
      }
      FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
    } finally {
      if (finalBmp !== source && !finalBmp.isRecycled) finalBmp.recycle()
      if (working !== source && working !== finalBmp && !working.isRecycled) working.recycle()
    }
  }.getOrNull()
