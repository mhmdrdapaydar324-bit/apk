package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.example.CardinalApplication
import com.example.data.media.*
import com.example.data.model.UserDto
import com.example.ui.theme.LocalCardinalColors
import com.example.util.Formatters
import java.io.File
import java.util.Locale
import kotlinx.coroutines.flow.distinctUntilChanged

enum class AttachTab(val label: String, val icon: ImageVector, val accentColor: Color) {
  GALLERY("گالری", Icons.Rounded.PhotoLibrary, Color(0xFF2AABEE)),
  FILE("فایل", Icons.Rounded.InsertDriveFile, Color(0xFF38BDF8)),
  MUSIC("موسیقی", Icons.Rounded.MusicNote, Color(0xFFF97316)),
  POLL("نظرسنجی", Icons.Rounded.BarChart, Color(0xFFF59E0B)),
  CONTACT("مخاطب", Icons.Rounded.Person, Color(0xFF22C55E)),
  LINK("ارسال با لینک", Icons.Rounded.Link, Color(0xFF8B5CF6)),
}

private const val MAX_MULTI_GALLERY_SELECT = 5

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelegramStyleAttachSheet(
  canCreatePoll: Boolean,
  contacts: List<UserDto>,
  initialSilent: Boolean = false,
  onDismiss: () -> Unit,
  onLoadContacts: () -> Unit,
  onOpenCreatePoll: () -> Unit,
  onSendContact: (Long) -> Unit,
  onSendLink: (url: String, type: String, caption: String) -> Unit,
  onEnqueueUploads: (uris: List<Uri>, caption: String, sendAsFile: Boolean, sendAsGif: Boolean, isSilent: Boolean) -> Unit,
) {
  val context = LocalContext.current
  val app = remember(context) { context.applicationContext as CardinalApplication }
  val mediaValidator = app.pomfUploadService
  val downloadManager = app.downloadManager
  val extColors = LocalCardinalColors.current

  var activeTab by remember { mutableStateOf(AttachTab.GALLERY) }
  var isSilent by remember(initialSilent) { mutableStateOf(initialSilent) }
  var sendGalleryAsFile by remember { mutableStateOf(false) }
  var sendGalleryAsGif by remember { mutableStateOf(false) }

  // Visual gallery state
  var hasVisualPerm by remember { mutableStateOf(DeviceMediaLoader.hasVisualMediaPermission(context)) }
  var hasLimitedVisual by remember {
    mutableStateOf(DeviceMediaLoader.hasLimitedVisualAccessOnly(context))
  }
  var galleryItems by remember { mutableStateOf<List<DeviceVisualMediaItem>>(emptyList()) }
  var isLoadingGallery by remember { mutableStateOf(false) }
  var isLoadingMoreGallery by remember { mutableStateOf(false) }
  var hasMoreGallery by remember { mutableStateOf(false) }
  var nextImageOffset by remember { mutableIntStateOf(0) }
  var nextVideoOffset by remember { mutableIntStateOf(0) }
  var galleryRefreshNonce by remember { mutableIntStateOf(0) }
  val galleryGridState = rememberLazyGridState()
  var selectedGalleryUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
  var galleryCaption by remember { mutableStateOf("") }
  val galleryPageSize = if (CardinalApplication.effectiveUltraLowEnd) 48 else 90

  // Camera capture temp URI
  var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
  var editingPhotoUri by remember { mutableStateOf<Uri?>(null) }
  var sendAfterEdit by remember { mutableStateOf(false) }

  // File tab state
  var selectedFileInfo by remember { mutableStateOf<SelectedLocalFileInfo?>(null) }
  var fileCaption by remember { mutableStateOf("") }
  val recentDownloaded by downloadManager.recordsFlow.collectAsStateWithLifecycle()

  // Music tab state
  var hasAudioPerm by remember { mutableStateOf(DeviceMediaLoader.hasAudioPermission(context)) }
  var audioItems by remember { mutableStateOf<List<DeviceAudioItem>>(emptyList()) }
  var isLoadingAudio by remember { mutableStateOf(false) }
  var selectedAudioInfo by remember { mutableStateOf<SelectedLocalFileInfo?>(null) }
  var audioCaption by remember { mutableStateOf("") }

  // Contact tab state
  var contactQuery by remember { mutableStateOf("") }

  // Link tab state
  var linkUrl by remember { mutableStateOf("") }
  var linkCaption by remember { mutableStateOf("") }
  var linkType by remember { mutableStateOf("auto") }

  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner) {
    val obs = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        hasVisualPerm = DeviceMediaLoader.hasVisualMediaPermission(context)
        hasLimitedVisual = DeviceMediaLoader.hasLimitedVisualAccessOnly(context)
        hasAudioPerm = DeviceMediaLoader.hasAudioPermission(context)
        if (activeTab == AttachTab.GALLERY && hasVisualPerm) {
          galleryRefreshNonce++
        }
      }
    }
    lifecycleOwner.lifecycle.addObserver(obs)
    onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
  }

  DisposableEffect(hasVisualPerm, activeTab, context) {
    if (activeTab != AttachTab.GALLERY || !hasVisualPerm) {
      return@DisposableEffect onDispose { }
    }
    val handler = Handler(Looper.getMainLooper())
    val triggerRefresh = Runnable { galleryRefreshNonce++ }
    val observer =
      object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
          handler.removeCallbacks(triggerRefresh)
          handler.postDelayed(triggerRefresh, 300L)
        }
      }
    val resolver = context.contentResolver
    runCatching {
      resolver.registerContentObserver(
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
        true,
        observer,
      )
      resolver.registerContentObserver(
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
        true,
        observer,
      )
    }
    onDispose {
      handler.removeCallbacks(triggerRefresh)
      runCatching { resolver.unregisterContentObserver(observer) }
    }
  }

  LaunchedEffect(hasVisualPerm, activeTab, galleryRefreshNonce, galleryPageSize) {
    if (activeTab == AttachTab.GALLERY && hasVisualPerm) {
      val isInitialLoad = galleryRefreshNonce == 0 || galleryItems.isEmpty()
      if (isInitialLoad) isLoadingGallery = true
      isLoadingMoreGallery = false
      try {
        val page =
          DeviceMediaLoader.loadVisualMediaPage(
            context = context,
            pageSize = galleryPageSize,
            imageOffset = 0,
            videoOffset = 0,
          )
        galleryItems = page.items
        nextImageOffset = page.nextImageOffset
        nextVideoOffset = page.nextVideoOffset
        hasMoreGallery = page.hasMore
        if (galleryRefreshNonce == 0 && page.items.isNotEmpty()) {
          galleryGridState.scrollToItem(0)
        }
      } finally {
        isLoadingGallery = false
      }
    }
  }

  LaunchedEffect(activeTab, hasVisualPerm, galleryPageSize) {
    if (activeTab != AttachTab.GALLERY || !hasVisualPerm) return@LaunchedEffect
    snapshotFlow {
      val info = galleryGridState.layoutInfo
      val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
      Triple(lastVisible, info.totalItemsCount, galleryItems.size)
    }
      .distinctUntilChanged()
      .collect { (lastVisible, _, loadedCount) ->
        if (
          loadedCount > 0 &&
            hasMoreGallery &&
            !isLoadingGallery &&
            !isLoadingMoreGallery &&
            lastVisible >= loadedCount - 12
        ) {
          isLoadingMoreGallery = true
          try {
            val prevImgOff = nextImageOffset
            val prevVidOff = nextVideoOffset
            val page =
              DeviceMediaLoader.loadVisualMediaPage(
                context = context,
                pageSize = galleryPageSize,
                imageOffset = prevImgOff,
                videoOffset = prevVidOff,
              )
            val existingIds = galleryItems.mapTo(HashSet(galleryItems.size + page.items.size)) { it.id }
            val fresh = page.items.filter { it.id !in existingIds }
            if (fresh.isNotEmpty()) {
              // Append older items without re-sorting visible top rows
              galleryItems = galleryItems + fresh
            }
            nextImageOffset = page.nextImageOffset
            nextVideoOffset = page.nextVideoOffset
            hasMoreGallery =
              page.hasMore &&
                (fresh.isNotEmpty() ||
                  page.nextImageOffset > prevImgOff ||
                  page.nextVideoOffset > prevVidOff)
          } finally {
            isLoadingMoreGallery = false
          }
        }
      }
  }

  LaunchedEffect(hasAudioPerm, activeTab) {
    if (activeTab == AttachTab.MUSIC && hasAudioPerm && audioItems.isEmpty()) {
      isLoadingAudio = true
      audioItems = DeviceMediaLoader.loadAudioFiles(context, limit = 100)
      isLoadingAudio = false
    }
  }

  LaunchedEffect(activeTab) {
    if (activeTab == AttachTab.CONTACT) {
      onLoadContacts()
    }
  }

  val cameraLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
      val captured = pendingCameraUri
      pendingCameraUri = null
      if (saved && captured != null) {
        selectedGalleryUris = listOf(captured)
        sendAfterEdit = true
        editingPhotoUri = captured
      }
    }

  val launchCamera: () -> Unit = {
    runCatching {
      val dir = File(context.cacheDir, "cardinal_temp").apply { mkdirs() }
      val file = File(dir, "cam_${System.currentTimeMillis()}.jpg")
      val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
      pendingCameraUri = uri
      cameraLauncher.launch(uri)
    }.onFailure {
      Toast.makeText(context, "باز کردن دوربین امکان‌پذیر نشد.", Toast.LENGTH_SHORT).show()
    }
  }

  val cameraPermLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) launchCamera()
      else Toast.makeText(context, "برای استفاده از دوربین، مجوز دوربین لازم است.", Toast.LENGTH_SHORT).show()
    }

  val visualPermLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      hasVisualPerm = DeviceMediaLoader.hasVisualMediaPermission(context)
      hasLimitedVisual = DeviceMediaLoader.hasLimitedVisualAccessOnly(context)
    }

  val audioPermLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasAudioPerm = granted
    }

  val multiVisualPicker =
    rememberLauncherForActivityResult(
      ActivityResultContracts.PickMultipleVisualMedia(MAX_MULTI_GALLERY_SELECT)
    ) { uris ->
      if (uris.isNotEmpty()) {
        selectedGalleryUris = (selectedGalleryUris + uris).distinct().take(MAX_MULTI_GALLERY_SELECT)
      }
    }

  val filePicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        selectedFileInfo = mediaValidator.inspectUri(context, uri)
      }
    }

  val audioFilePicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        selectedAudioInfo = mediaValidator.inspectUri(context, uri)
      }
    }

  val config = LocalConfiguration.current
  val sheetHeight = (config.screenHeightDp * 0.62f).dp.coerceIn(390.dp, 540.dp)
  val sheetBg = if (extColors.isDark) Color(0xFF171E29) else Color(0xFFFFFFFF)
  val bottomBarBg = if (extColors.isDark) Color(0xFF141A24) else Color(0xFFF8FAFC)
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    containerColor = sheetBg,
    dragHandle = {
      Box(
        modifier =
          Modifier.padding(top = 10.dp, bottom = 6.dp)
            .size(width = 38.dp, height = 4.dp)
            .clip(CircleShape)
            .background(extColors.textDim.copy(alpha = 0.4f))
      )
    },
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .height(sheetHeight)
          .navigationBarsPadding(),
    ) {
      // 1) Scrollable content area — never pushes the bottom tab bar offscreen
      Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        when (activeTab) {
          AttachTab.GALLERY -> {
            if (!hasVisualPerm) {
              GalleryPermissionPrompt(
                onRequestPermission = {
                  visualPermLauncher.launch(DeviceMediaLoader.visualMediaPermissionsToRequest())
                },
                onPickWithSystemPicker = {
                  multiVisualPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                  )
                },
                onOpenCamera = {
                  val granted =
                    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                      PackageManager.PERMISSION_GRANTED
                  if (granted) launchCamera()
                  else cameraPermLauncher.launch(Manifest.permission.CAMERA)
                },
              )
            } else {
              Column(modifier = Modifier.fillMaxSize()) {
                if (hasLimitedVisual) {
                  Row(
                    modifier =
                      Modifier.fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text(
                      text = "دسترسی محدود فعال است؛ برای نمایش اسکرین‌شات‌ها و عکس‌های جدید دسترسی را به‌روز کنید",
                      style = MaterialTheme.typography.labelSmall,
                      color = extColors.textSecondary,
                      modifier = Modifier.weight(1f),
                    )
                    TextButton(
                      onClick = {
                        visualPermLauncher.launch(DeviceMediaLoader.visualMediaPermissionsToRequest())
                      },
                      contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                      Text("به‌روزرسانی دسترسی", fontSize = 11.5.sp)
                    }
                  }
                }
                if (isLoadingGallery) {
                  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(strokeWidth = 2.5.dp, color = extColors.accent)
                  }
                } else {
                  val density = LocalDensity.current
                  val ultraLite = CardinalApplication.effectiveUltraLowEnd
                  val thumbPx =
                    remember(density, ultraLite) {
                      if (ultraLite) with(density) { 100.dp.roundToPx() }.coerceIn(110, 150)
                      else with(density) { 140.dp.roundToPx() }.coerceIn(180, 280)
                    }
                  val selectedIndexByUri =
                    remember(selectedGalleryUris) {
                      if (selectedGalleryUris.isEmpty()) emptyMap()
                      else HashMap<Uri, Int>(selectedGalleryUris.size * 2).apply {
                        selectedGalleryUris.forEachIndexed { idx, uri -> put(uri, idx) }
                      }
                    }
                  val galleryTileShape = remember { RoundedCornerShape(8.dp) }
                  val videoBadgeShape = remember { RoundedCornerShape(6.dp) }
                  val tilePlaceholderBg =
                    remember(extColors.isDark) {
                      if (extColors.isDark) Color(0xFF1F2633) else Color(0xFFEDF1F5)
                    }
                  LazyVerticalGrid(
                    state = galleryGridState,
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier.fillMaxSize().testTag("attach_gallery_grid"),
                  ) {
                    item(key = "camera_tile") {
                      val camBrush =
                        if (extColors.isDark) {
                          Brush.verticalGradient(listOf(Color(0xFF263040), Color(0xFF1A222E)))
                        } else {
                          Brush.verticalGradient(listOf(Color(0xFFE8EEF5), Color(0xFFD8E1EC)))
                        }
                      Box(
                        modifier =
                          Modifier.aspectRatio(1f)
                            .clip(galleryTileShape)
                            .background(camBrush)
                            .clickable {
                              val granted =
                                ContextCompat.checkSelfPermission(
                                  context,
                                  Manifest.permission.CAMERA,
                                ) == PackageManager.PERMISSION_GRANTED
                              if (granted) launchCamera()
                              else cameraPermLauncher.launch(Manifest.permission.CAMERA)
                            }
                            .testTag("attach_camera_tile"),
                        contentAlignment = Alignment.Center,
                      ) {
                        Column(
                          horizontalAlignment = Alignment.CenterHorizontally,
                          verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                          Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = "دوربین",
                            tint = extColors.textPrimary,
                            modifier = Modifier.size(30.dp),
                          )
                          Text(
                            text = "دوربین",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = extColors.textPrimary,
                          )
                        }
                      }
                    }

                    item(key = "pick_gallery_tile") {
                      val pickerBrush =
                        if (extColors.isDark) {
                          Brush.verticalGradient(
                            listOf(
                              extColors.accent.copy(alpha = 0.30f),
                              extColors.accent.copy(alpha = 0.16f),
                            )
                          )
                        } else {
                          Brush.verticalGradient(
                            listOf(
                              extColors.accent.copy(alpha = 0.18f),
                              extColors.accent.copy(alpha = 0.08f),
                            )
                          )
                        }
                      Box(
                        modifier =
                          Modifier.aspectRatio(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(pickerBrush)
                            .border(
                              width = 1.dp,
                              color = extColors.accent.copy(alpha = 0.35f),
                              shape = RoundedCornerShape(8.dp),
                            )
                            .clickable {
                              multiVisualPicker.launch(
                                PickVisualMediaRequest(
                                  ActivityResultContracts.PickVisualMedia.ImageAndVideo
                                )
                              )
                            }
                            .testTag("attach_pick_gallery_tile"),
                        contentAlignment = Alignment.Center,
                      ) {
                        Column(
                          horizontalAlignment = Alignment.CenterHorizontally,
                          verticalArrangement = Arrangement.spacedBy(4.dp),
                          modifier = Modifier.padding(horizontal = 4.dp),
                        ) {
                          Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = "انتخاب از گالری",
                            tint = extColors.accentText,
                            modifier = Modifier.size(30.dp),
                          )
                          Text(
                            text = "انتخاب از گالری",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = extColors.accentText,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                          )
                        }
                      }
                    }

                    items(
                      items = galleryItems,
                      key = { it.id },
                      contentType = { if (it.isVideo) "vid" else "img" },
                    ) { item ->
                      val selIdx = selectedIndexByUri[item.uri] ?: -1
                      val isSelected = selIdx >= 0
                      val tileScale = if (isSelected) 0.94f else 1f
                      Box(
                        modifier =
                          Modifier.aspectRatio(1f)
                            .clip(galleryTileShape)
                            .background(tilePlaceholderBg)
                            .clickable {
                              selectedGalleryUris =
                                if (isSelected) {
                                  selectedGalleryUris.filterNot { it == item.uri }
                                } else if (selectedGalleryUris.size < MAX_MULTI_GALLERY_SELECT) {
                                  selectedGalleryUris + item.uri
                                } else {
                                  Toast.makeText(
                                    context,
                                    "حداکثر ${Formatters.formatInt(MAX_MULTI_GALLERY_SELECT)} مورد هم‌زمان قابل انتخاب است.",
                                    Toast.LENGTH_SHORT,
                                  ).show()
                                  selectedGalleryUris
                                }
                            },
                      ) {
                        val req =
                          remember(item.uri, context, thumbPx) {
                            ImageRequest.Builder(context)
                              .data(item.uri)
                              .size(thumbPx, thumbPx)
                              .precision(Precision.INEXACT)
                              .bitmapConfig(
                                if (CardinalApplication.effectiveLowRam) Bitmap.Config.RGB_565
                                else Bitmap.Config.ARGB_8888
                              )
                              .crossfade(false)
                              .build()
                          }
                        AsyncImage(
                          model = req,
                          contentDescription = item.displayName,
                          contentScale = ContentScale.Crop,
                          modifier =
                            Modifier.fillMaxSize().graphicsLayer {
                              scaleX = tileScale
                              scaleY = tileScale
                            },
                        )

                        if (isSelected) {
                          Box(
                            modifier =
                              Modifier.fillMaxSize()
                                .border(2.5.dp, extColors.accent, galleryTileShape)
                          )
                        }

                        if (item.isVideo) {
                          Row(
                            modifier =
                              Modifier.align(Alignment.BottomStart)
                                .padding(4.dp)
                                .clip(videoBadgeShape)
                                .background(Color.Black.copy(alpha = 0.62f))
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                          ) {
                            Icon(
                              imageVector = Icons.Rounded.PlayArrow,
                              contentDescription = null,
                              tint = Color.White,
                              modifier = Modifier.size(12.dp),
                            )
                            Text(
                              text = Formatters.formatDurationMs(item.durationMs.toInt()),
                              color = Color.White,
                              fontSize = 10.sp,
                              fontWeight = FontWeight.Medium,
                            )
                          }
                        }

                        // Numbered selection circle (top-end = top-left in RTL)
                        Box(
                          modifier =
                            Modifier.align(Alignment.TopEnd)
                              .padding(5.dp)
                              .size(24.dp)
                              .clip(CircleShape)
                              .background(
                                if (isSelected) extColors.accent
                                else Color.Black.copy(alpha = 0.30f)
                              )
                              .border(
                                width = if (isSelected) 1.5.dp else 1.8.dp,
                                color = Color.White,
                                shape = CircleShape,
                              ),
                          contentAlignment = Alignment.Center,
                        ) {
                          if (isSelected) {
                            Text(
                              text = Formatters.formatInt(selIdx + 1),
                              color = Color.White,
                              fontSize = 12.sp,
                              fontWeight = FontWeight.Bold,
                            )
                          }
                        }
                      }
                    }

                    if (isLoadingMoreGallery) {
                      item(key = "gallery_loading_more", span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                          modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                          contentAlignment = Alignment.Center,
                        ) {
                          CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = extColors.accent,
                            modifier = Modifier.size(22.dp),
                          )
                        }
                      }
                    }
                  }
                }
              }
            }
          }

          AttachTab.FILE -> {
            Column(
              modifier =
                Modifier.fillMaxSize()
                  .verticalScroll(rememberScrollState())
                  .padding(horizontal = 16.dp, vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF38BDF8).copy(alpha = if (extColors.isDark) 0.14f else 0.10f),
                border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.35f)),
                modifier =
                  Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { filePicker.launch(arrayOf("*/*")) }
                    .testTag("attach_pick_file_card"),
              ) {
                Row(
                  modifier = Modifier.padding(14.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Box(
                    modifier =
                      Modifier.size(44.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF38BDF8)),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.FolderOpen,
                      contentDescription = null,
                      tint = Color.White,
                    )
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = "انتخاب فایل از حافظه گوشی",
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                      color = extColors.textPrimary,
                    )
                    Text(
                      text = "حداکثر حجم ۱ گیگابایت • فرمت‌های مجاز: عکس، ویدیو، صوت، PDF، 7z و اسناد",
                      style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                      color = extColors.textSecondary,
                      maxLines = 2,
                    )
                  }
                }
              }

              val fInfo = selectedFileInfo
              if (fInfo != null) {
                InstantSelectedFileCard(
                  info = fInfo,
                  caption = fileCaption,
                  isSilent = isSilent,
                  onToggleSilent = { isSilent = !isSilent },
                  onCaptionChange = { if (it.length <= 1024) fileCaption = it },
                  onClear = { selectedFileInfo = null },
                  onSendClick = {
                    val cap = fileCaption
                    val silentNow = isSilent
                    onDismiss()
                    onEnqueueUploads(listOf(fInfo.uri), cap, true, false, silentNow)
                  },
                )
              } else if (recentDownloaded.isNotEmpty()) {
                Text(
                  text = "فایل‌های دانلودشده اخیر",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.SemiBold,
                  color = extColors.textSecondary,
                  modifier = Modifier.padding(top = 4.dp),
                )
                recentDownloaded.take(8).forEach { rec ->
                  val f = remember(rec.localPath) { File(rec.localPath) }
                  if (f.exists()) {
                    val badgeColor =
                      when (rec.category) {
                        DownloadCategory.IMAGE -> Color(0xFF2AABEE)
                        DownloadCategory.GIF -> Color(0xFFEC4899)
                        DownloadCategory.VIDEO -> Color(0xFF8B5CF6)
                        DownloadCategory.VOICE -> Color(0xFFF97316)
                        DownloadCategory.FILE -> Color(0xFF38BDF8)
                      }
                    val badgeIcon =
                      when (rec.category) {
                        DownloadCategory.IMAGE -> Icons.Rounded.Image
                        DownloadCategory.GIF -> Icons.Rounded.Image
                        DownloadCategory.VIDEO -> Icons.Rounded.Videocam
                        DownloadCategory.VOICE -> Icons.Rounded.MusicNote
                        DownloadCategory.FILE -> Icons.Rounded.InsertDriveFile
                      }
                    Surface(
                      shape = RoundedCornerShape(12.dp),
                      color = extColors.groupedBackground,
                      border = BorderStroke(0.5.dp, extColors.cardBorder),
                      modifier =
                        Modifier.fillMaxWidth()
                          .clip(RoundedCornerShape(12.dp))
                          .clickable {
                            selectedFileInfo =
                              SelectedLocalFileInfo(
                                uri = Uri.fromFile(f),
                                displayName = rec.fileName,
                                sizeBytes = rec.sizeBytes,
                                mimeType = rec.mimeType,
                                extension = rec.fileName.substringAfterLast('.', "").lowercase(Locale.US),
                                validation = PomfUploadService.validateFile(rec.fileName, rec.sizeBytes),
                              )
                          },
                    ) {
                      Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                      ) {
                        Box(
                          modifier =
                            Modifier.size(38.dp)
                              .clip(RoundedCornerShape(10.dp))
                              .background(badgeColor.copy(alpha = 0.16f)),
                          contentAlignment = Alignment.Center,
                        ) {
                          Icon(
                            imageVector = badgeIcon,
                            contentDescription = null,
                            tint = badgeColor,
                            modifier = Modifier.size(20.dp),
                          )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                          Text(
                            text = rec.fileName,
                            style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp),
                            color = extColors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                          Text(
                            text = Formatters.formatFileSize(rec.sizeBytes),
                            style = MaterialTheme.typography.labelSmall,
                            color = extColors.textSecondary,
                          )
                        }
                      }
                    }
                  }
                }
              }
            }
          }

          AttachTab.MUSIC -> {
            Column(
              modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = { audioFilePicker.launch(arrayOf("audio/*")) },
                border = BorderStroke(1.dp, Color(0xFFF97316).copy(alpha = 0.45f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFF97316)),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
              ) {
                Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("انتخاب فایل صوتی از پوشه‌ها", fontWeight = FontWeight.SemiBold)
              }

              val aInfo = selectedAudioInfo
              if (aInfo != null) {
                InstantSelectedFileCard(
                  info = aInfo,
                  caption = audioCaption,
                  isSilent = isSilent,
                  onToggleSilent = { isSilent = !isSilent },
                  onCaptionChange = { if (it.length <= 1024) audioCaption = it },
                  onClear = { selectedAudioInfo = null },
                  onSendClick = {
                    val cap = audioCaption
                    val silentNow = isSilent
                    onDismiss()
                    onEnqueueUploads(listOf(aInfo.uri), cap, true, false, silentNow)
                  },
                )
              } else if (!hasAudioPerm) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                  Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.MusicNote,
                      contentDescription = null,
                      tint = Color(0xFFF97316).copy(alpha = 0.7f),
                      modifier = Modifier.size(40.dp),
                    )
                    Text(
                      text = "برای نمایش فهرست موسیقی‌های گوشی، مجوز صوتی را فعال کنید.",
                      style = MaterialTheme.typography.bodyMedium,
                      color = extColors.textSecondary,
                      textAlign = TextAlign.Center,
                    )
                    Button(
                      onClick = {
                        audioPermLauncher.launch(DeviceMediaLoader.audioPermissionToRequest())
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF97316)),
                      modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                      Text("نمایش لیست موسیقی‌ها", color = Color.White)
                    }
                  }
                }
              } else if (isLoadingAudio) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                  CircularProgressIndicator(strokeWidth = 2.5.dp, color = Color(0xFFF97316))
                }
              } else if (audioItems.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                  Text(
                    text = "فایل صوتی روی حافظه گوشی پیدا نشد.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = extColors.textSecondary,
                  )
                }
              } else {
                LazyColumn(
                  modifier = Modifier.weight(1f),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  items(audioItems, key = { it.id }, contentType = { "audio_item" }) { audio ->
                    Surface(
                      shape = RoundedCornerShape(12.dp),
                      color = extColors.groupedBackground,
                      border = BorderStroke(0.5.dp, extColors.cardBorder),
                      modifier =
                        Modifier.fillMaxWidth()
                          .clip(RoundedCornerShape(12.dp))
                          .clickable {
                            selectedAudioInfo = mediaValidator.inspectUri(context, audio.uri)
                          },
                    ) {
                      Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                      ) {
                        Box(
                          modifier =
                            Modifier.size(42.dp)
                              .clip(CircleShape)
                              .background(Color(0xFFF97316).copy(alpha = 0.16f)),
                          contentAlignment = Alignment.Center,
                        ) {
                          Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = Color(0xFFF97316),
                          )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                          Text(
                            text = audio.title,
                            style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp),
                            color = extColors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                          Text(
                            text =
                              "${audio.artist} • ${Formatters.formatDurationMs(audio.durationMs.toInt())} • ${Formatters.formatFileSize(audio.sizeBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = extColors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                        }
                      }
                    }
                  }
                }
              }
            }
          }

          AttachTab.POLL -> {
            Box(modifier = Modifier.fillMaxSize())
          }

          AttachTab.CONTACT -> {
            val filteredContacts =
              remember(contacts, contactQuery) {
                val unique = contacts.distinctBy { it.id }
                val q = contactQuery.trim().lowercase(Locale.US)
                if (q.isEmpty()) unique
                else {
                  unique.filter { u ->
                    u.fullName.lowercase(Locale.US).contains(q) ||
                      u.phone.orEmpty().lowercase(Locale.US).contains(q) ||
                      u.username.orEmpty().lowercase(Locale.US).contains(q)
                  }
                }
              }
            Column(
              modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              CardinalTextField(
                value = contactQuery,
                onValueChange = { contactQuery = it },
                label = { Text("جستجو در مخاطبین...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
              )
              if (filteredContacts.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                  Text(
                    text = "مخاطبی یافت نشد.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = extColors.textSecondary,
                  )
                }
              } else {
                LazyColumn(
                  modifier = Modifier.weight(1f),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  items(filteredContacts, key = { it.id }, contentType = { "contact_item" }) { contact ->
                    Surface(
                      shape = RoundedCornerShape(12.dp),
                      color = extColors.groupedBackground,
                      modifier =
                        Modifier.fillMaxWidth()
                          .clip(RoundedCornerShape(12.dp))
                          .clickable { onSendContact(contact.id) },
                    ) {
                      Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                      ) {
                        CardinalAvatar(
                          title = contact.fullName,
                          avatarUrl = contact.avatarUrl,
                          avatarColor = contact.avatarColor,
                          avatarIsHeavy = contact.avatarIsHeavy,
                          isSupportBot = contact.isSupportBot,
                          size = 40.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                          Text(
                            text = contact.fullName,
                            style = MaterialTheme.typography.titleSmall,
                            color = extColors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                          val sub = contact.phone ?: contact.username?.let { "@$it" }
                          if (!sub.isNullOrBlank()) {
                            Text(
                              text = Formatters.ltrIsolate(sub),
                              style = MaterialTheme.typography.labelSmall,
                              color = extColors.textSecondary,
                              maxLines = 1,
                            )
                          }
                        }
                      }
                    }
                  }
                }
              }
            }
          }

          AttachTab.LINK -> {
            Column(
              modifier =
                Modifier.fillMaxSize()
                  .verticalScroll(rememberScrollState())
                  .padding(horizontal = 16.dp, vertical = 10.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(
                text = "ارسال با لینک مستقیم",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = extColors.textPrimary,
              )
              CardinalTextField(
                value = linkUrl,
                onValueChange = { linkUrl = it },
                label = { Text("لینک مستقیم (https://...)") },
                singleLine = true,
                isLtr = true,
                modifier = Modifier.fillMaxWidth(),
              )
              Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                listOf(
                    "auto" to "خودکار",
                    "image_link" to "تصویر",
                    "video_link" to "ویدیو",
                    "file_link" to "فایل",
                  )
                  .forEach { (typeKey, label) ->
                    FilterChip(
                      selected = linkType == typeKey,
                      onClick = { linkType = typeKey },
                      label = { Text(label) },
                    )
                  }
              }
              CardinalTextField(
                value = linkCaption,
                onValueChange = { if (it.length <= 1024) linkCaption = it },
                label = { Text("کپشن اختیاری (پشتیبانی از ||اسپویلر||)") },
                singleLine = false,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth(),
              )
              AssistChip(
                onClick = {
                  val next =
                    if (linkCaption.isBlank()) "||متن مخفی||" else "$linkCaption ||متن مخفی||"
                  if (next.length <= 1024) linkCaption = next
                },
                label = { Text("افزودن متن اسپویلر ||...||") },
                leadingIcon = {
                  Icon(
                    Icons.Default.VisibilityOff,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                },
              )
              Button(
                onClick = { if (linkUrl.isNotBlank()) onSendLink(linkUrl, linkType, linkCaption) },
                enabled = linkUrl.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6)),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
              ) {
                Text("ارسال لینک", color = Color.White, fontWeight = FontWeight.Bold)
              }
            }
          }
        }
      }

      HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)

      // 2) Pinned bottom area — 100% visible from the very first frame!
      if (selectedGalleryUris.isNotEmpty() && activeTab == AttachTab.GALLERY) {
        val shortVideoCount =
          remember(selectedGalleryUris, galleryItems) {
            val byUri = galleryItems.associateBy { it.uri }
            selectedGalleryUris.count { uri ->
              val item = byUri[uri]
              item != null && item.isVideo && item.durationMs in 1L..19_999L
            }
          }
        val canSendSelectionAsGif = !sendGalleryAsFile && shortVideoCount > 0
        LaunchedEffect(canSendSelectionAsGif) {
          if (!canSendSelectionAsGif && sendGalleryAsGif) {
            sendGalleryAsGif = false
          }
        }
        val firstSelectedImageUri =
          remember(selectedGalleryUris, galleryItems, context) {
            val byUri = galleryItems.associateBy { it.uri }
            selectedGalleryUris.firstOrNull { uri ->
              val item = byUri[uri]
              if (item != null) {
                !item.isVideo
              } else {
                val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
                mime.startsWith("image/", ignoreCase = true) ||
                  uri.path?.endsWith(".jpg", ignoreCase = true) == true ||
                  uri.path?.endsWith(".jpeg", ignoreCase = true) == true ||
                  uri.path?.endsWith(".png", ignoreCase = true) == true
              }
            }
          }
        GallerySendSelectionBar(
          selectedCount = selectedGalleryUris.size,
          caption = galleryCaption,
          isSilent = isSilent,
          sendAsFile = sendGalleryAsFile,
          canEditPhoto = !sendGalleryAsFile && firstSelectedImageUri != null,
          canSendAsGif = canSendSelectionAsGif,
          sendAsGif = sendGalleryAsGif && canSendSelectionAsGif,
          onEditPhotoClick = {
            if (firstSelectedImageUri != null) {
              sendAfterEdit = false
              editingPhotoUri = firstSelectedImageUri
            }
          },
          onToggleSilent = { isSilent = !isSilent },
          onToggleSendAsFile = {
            val next = !sendGalleryAsFile
            sendGalleryAsFile = next
            if (next) sendGalleryAsGif = false
          },
          onToggleSendAsGif = {
            if (canSendSelectionAsGif) {
              sendGalleryAsGif = !sendGalleryAsGif
            }
          },
          onCaptionChange = { if (it.length <= 1024) galleryCaption = it },
          onClearSelection = {
            selectedGalleryUris = emptyList()
            sendGalleryAsFile = false
            sendGalleryAsGif = false
          },
          onSendClick = {
            val queue = selectedGalleryUris.toList()
            val cap = galleryCaption
            val asFile = sendGalleryAsFile
            val asGif = sendGalleryAsGif && canSendSelectionAsGif
            val silentNow = isSilent
            onDismiss()
            onEnqueueUploads(queue, cap, asFile, asGif, silentNow)
          },
          backgroundColor = bottomBarBg,
        )
      } else {
        TelegramAttachBottomBar(
          activeTab = activeTab,
          canCreatePoll = canCreatePoll,
          backgroundColor = bottomBarBg,
          onSelectTab = { tab ->
            if (tab == AttachTab.POLL) {
              onOpenCreatePoll()
            } else {
              activeTab = tab
            }
          },
        )
      }
      editingPhotoUri?.let { targetUri ->
        CardinalPhotoEditorDialog(
          imageUri = targetUri,
          saveButtonLabel = if (sendAfterEdit) "ارسال" else "ذخیره",
          onDismiss = {
            editingPhotoUri = null
            sendAfterEdit = false
          },
          onSaveEdited = { editedUri ->
            val shouldSendNow = sendAfterEdit
            editingPhotoUri = null
            sendAfterEdit = false
            if (shouldSendNow) {
              onDismiss()
              onEnqueueUploads(listOf(editedUri), "", false, false, isSilent)
            } else {
              selectedGalleryUris =
                selectedGalleryUris.map { if (it == targetUri) editedUri else it }
            }
          },
        )
      }
    }
  }
}

@Composable
private fun GallerySendSelectionBar(
  selectedCount: Int,
  caption: String,
  isSilent: Boolean,
  sendAsFile: Boolean,
  canEditPhoto: Boolean,
  canSendAsGif: Boolean,
  sendAsGif: Boolean,
  onEditPhotoClick: () -> Unit,
  onToggleSilent: () -> Unit,
  onToggleSendAsFile: () -> Unit,
  onToggleSendAsGif: () -> Unit,
  onCaptionChange: (String) -> Unit,
  onClearSelection: () -> Unit,
  onSendClick: () -> Unit,
  backgroundColor: Color,
) {
  val extColors = LocalCardinalColors.current
  Column(modifier = Modifier.fillMaxWidth().background(backgroundColor)) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 12.dp, vertical = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (canEditPhoto) {
        FilterChip(
          selected = false,
          onClick = onEditPhotoClick,
          label = { Text("ویرایش عکس", fontSize = 11.sp) },
          leadingIcon = {
            Icon(
              imageVector = Icons.Rounded.Edit,
              contentDescription = null,
              modifier = Modifier.size(15.dp),
            )
          },
          modifier = Modifier.testTag("attach_edit_photo_chip"),
        )
      }
      FilterChip(
        selected = sendAsFile,
        onClick = onToggleSendAsFile,
        label = {
          Text(
            text = if (sendAsFile) "ارسال به‌صورت فایل" else "ارسال با پیش‌نمایش",
            fontSize = 11.sp,
          )
        },
        leadingIcon = {
          Icon(
            imageVector = if (sendAsFile) Icons.Rounded.InsertDriveFile else Icons.Rounded.Image,
            contentDescription = null,
            modifier = Modifier.size(15.dp),
          )
        },
      )
      if (canSendAsGif) {
        FilterChip(
          selected = sendAsGif,
          onClick = onToggleSendAsGif,
          label = { Text("ارسال به عنوان گیف", fontSize = 11.sp) },
          leadingIcon = {
            Icon(
              imageVector = Icons.Rounded.Gif,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
          },
          modifier = Modifier.testTag("attach_send_as_gif_chip"),
        )
      }
      FilterChip(
        selected = isSilent,
        onClick = onToggleSilent,
        label = { Text(if (isSilent) "بی‌صدا 🔕" else "با صدا", fontSize = 11.sp) },
        leadingIcon = {
          Icon(
            imageVector = if (isSilent) Icons.Rounded.NotificationsOff else Icons.Rounded.Notifications,
            contentDescription = null,
            modifier = Modifier.size(15.dp),
          )
        },
      )
    }
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = 64.dp)
        .padding(start = 10.dp, end = 10.dp, bottom = 10.dp, top = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // Start (Right in RTL): Blue circular send button with count badge
    Box(
      modifier =
        Modifier.size(48.dp)
          .clip(CircleShape)
          .clickable(onClick = onSendClick)
          .testTag("attach_gallery_send_button"),
      contentAlignment = Alignment.Center,
    ) {
      Box(
        modifier =
          Modifier.size(44.dp)
            .clip(CircleShape)
            .background(extColors.accent),
        contentAlignment = Alignment.Center,
      ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.Send,
            contentDescription = "ارسال رسانه‌های انتخاب‌شده",
            tint = Color.White,
            modifier = Modifier.size(20.dp),
          )
        }
      }
      Box(
        modifier =
          Modifier.align(Alignment.TopEnd)
            .size(19.dp)
            .clip(CircleShape)
            .background(Color.White)
            .border(1.5.dp, extColors.accent, CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = Formatters.formatInt(selectedCount),
          color = extColors.accent,
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
        )
      }
    }

    // Center: Pill caption input
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = if (extColors.isDark) Color(0xFF0F141D) else Color(0xFFEFF3F8),
      border =
        if (extColors.isDark) BorderStroke(0.5.dp, Color.White.copy(alpha = 0.08f)) else null,
      modifier = Modifier.weight(1f),
    ) {
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .heightIn(min = 44.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.CenterStart,
      ) {
        if (caption.isEmpty()) {
          Text(
            text = "افزودن کپشن...",
            style = MaterialTheme.typography.bodyMedium,
            color = extColors.textDim,
          )
        }
        BasicTextField(
          value = caption,
          onValueChange = onCaptionChange,
          singleLine = true,
          textStyle = MaterialTheme.typography.bodyMedium.copy(color = extColors.textPrimary),
          cursorBrush = SolidColor(extColors.accent),
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }

    // Clear selection button
    IconButton(onClick = onClearSelection) {
      Icon(
        imageVector = Icons.Default.Close,
        contentDescription = "لغو انتخاب",
        tint = extColors.textSecondary,
        modifier = Modifier.size(20.dp),
      )
    }
  }
  }
}

@Composable
private fun TelegramAttachBottomBar(
  activeTab: AttachTab,
  canCreatePoll: Boolean,
  backgroundColor: Color,
  onSelectTab: (AttachTab) -> Unit,
) {
  val extColors = LocalCardinalColors.current
  val visibleTabs =
    remember(canCreatePoll) {
      AttachTab.entries.filter { it != AttachTab.POLL || canCreatePoll }
    }

  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .height(72.dp)
          .background(backgroundColor)
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      visibleTabs.forEach { tab ->
        val isActive = tab == activeTab
        val tabColor = tab.accentColor
        val pillBg =
          if (isActive) tabColor.copy(alpha = if (extColors.isDark) 0.22f else 0.14f)
          else Color.Transparent
        val contentTint = if (isActive) tabColor else extColors.textSecondary
        Column(
          modifier =
            Modifier.clip(RoundedCornerShape(22.dp))
              .background(pillBg)
              .then(
                if (isActive) {
                  Modifier.border(
                    width = 0.8.dp,
                    color = tabColor.copy(alpha = 0.38f),
                    shape = RoundedCornerShape(22.dp),
                  )
                } else {
                  Modifier
                }
              )
              .clickable { onSelectTab(tab) }
              .padding(horizontal = 14.dp, vertical = 7.dp)
              .heightIn(min = 48.dp)
              .testTag("attach_tab_${tab.name.lowercase(Locale.US)}"),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          Icon(
            imageVector = tab.icon,
            contentDescription = tab.label,
            tint = contentTint,
            modifier = Modifier.size(22.dp),
          )
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = tab.label,
            fontSize = if (isActive) 11.5.sp else 11.sp,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
            color = contentTint,
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Composable
private fun GalleryPermissionPrompt(
  onRequestPermission: () -> Unit,
  onPickWithSystemPicker: () -> Unit,
  onOpenCamera: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  Column(
    modifier =
      Modifier.fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 24.dp, vertical = 16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Box(
      modifier =
        Modifier.size(56.dp)
          .clip(CircleShape)
          .background(Color(0xFF2AABEE).copy(alpha = 0.14f)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Rounded.PhotoLibrary,
        contentDescription = null,
        tint = Color(0xFF2AABEE),
        modifier = Modifier.size(28.dp),
      )
    }
    Spacer(modifier = Modifier.height(10.dp))
    Text(
      text = "برای نمایش عکس‌ها و ویدیوهای گالری، دسترسی رسانه را فعال کنید",
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
      color = extColors.textPrimary,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(14.dp))
    Button(
      onClick = onRequestPermission,
      colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2AABEE)),
      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
      Text("دادن دسترسی گالری", color = Color.White, fontWeight = FontWeight.Bold)
    }
    Spacer(modifier = Modifier.height(8.dp))
    OutlinedButton(
      onClick = onPickWithSystemPicker,
      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
      Text("انتخاب از گالری سیستمی")
    }
    Spacer(modifier = Modifier.height(4.dp))
    TextButton(
      onClick = onOpenCamera,
      modifier = Modifier.heightIn(min = 48.dp),
    ) {
      Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(6.dp))
      Text("گرفتن عکس با دوربین")
    }
  }
}

@Composable
private fun InstantSelectedFileCard(
  info: SelectedLocalFileInfo,
  caption: String,
  isSilent: Boolean,
  onToggleSilent: () -> Unit,
  onCaptionChange: (String) -> Unit,
  onClear: () -> Unit,
  onSendClick: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = extColors.groupedBackground,
      border = BorderStroke(1.dp, extColors.cardBorder),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector =
            when {
              info.mimeType?.startsWith("image/") == true -> Icons.Rounded.Image
              info.mimeType?.startsWith("video/") == true -> Icons.Rounded.Videocam
              info.mimeType?.startsWith("audio/") == true -> Icons.Rounded.AudioFile
              else -> Icons.Rounded.InsertDriveFile
            },
          contentDescription = null,
          tint = extColors.accent,
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = info.displayName,
            style = MaterialTheme.typography.titleSmall,
            color = extColors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          val sizeLabel =
            if (info.sizeBytes > 0L) Formatters.formatFileSize(info.sizeBytes) else "حجم نامشخص"
          val extLabel = info.extension.uppercase(Locale.US).ifBlank { "—" }
          Text(
            text = "$sizeLabel • $extLabel",
            style = MaterialTheme.typography.labelSmall,
            color = extColors.textSecondary,
          )
        }
        IconButton(onClick = onClear) {
          Icon(Icons.Default.Close, contentDescription = "حذف")
        }
      }
    }

    when (val v = info.validation) {
      is PomfValidationResult.Rejected -> {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = v.message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(10.dp),
          )
        }
      }
      is PomfValidationResult.Warning -> {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = Color(0xFFFEF3C7).copy(alpha = if (extColors.isDark) 0.18f else 0.95f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = v.message,
            style = MaterialTheme.typography.bodySmall,
            color = if (extColors.isDark) Color(0xFFFDE68A) else Color(0xFF92400E),
            modifier = Modifier.padding(10.dp),
          )
        }
      }
      is PomfValidationResult.Allowed -> Unit
    }

    CardinalTextField(
      value = caption,
      onValueChange = onCaptionChange,
      label = { Text("کپشن اختیاری (پشتیبانی از ||اسپویلر||)") },
      singleLine = false,
      maxLines = 2,
      modifier = Modifier.fillMaxWidth(),
    )

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      IconButton(
        onClick = onToggleSilent,
        modifier = Modifier.size(48.dp),
      ) {
        Icon(
          imageVector = if (isSilent) Icons.Rounded.NotificationsOff else Icons.Rounded.Notifications,
          contentDescription = if (isSilent) "خاموش کردن ارسال بی‌صدا" else "ارسال بی‌صدا",
          tint = if (isSilent) extColors.accentText else extColors.textSecondary,
        )
      }
      Button(
        onClick = onSendClick,
        enabled = info.validation !is PomfValidationResult.Rejected,
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("attach_instant_send_button"),
      ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
          Icon(
            Icons.AutoMirrored.Rounded.Send,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(if (isSilent) "ارسال بی‌صدا 🔕" else "ارسال", fontWeight = FontWeight.Bold)
      }
    }
  }
}
