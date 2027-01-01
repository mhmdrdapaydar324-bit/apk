package com.example.ui.components

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Size
import com.example.CardinalApplication
import com.example.data.local.DownloadPreferences
import com.example.data.media.DownloadCategory
import com.example.data.media.DownloadedFileRecord
import com.example.data.media.StorageSummary
import com.example.ui.theme.LocalCardinalColors
import com.example.util.Formatters
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private val ColorImages = Color(0xFF3B82F6)
private val ColorGifs = Color(0xFFEC4899)
private val ColorVoices = Color(0xFF10B981)
private val ColorVideos = Color(0xFFF59E0B)
private val ColorFiles = Color(0xFF8B5CF6)

@Composable
fun DownloadsStorageSummaryCard(
  summary: StorageSummary,
  onOpenManager: () -> Unit,
  onOpenDownloadedFiles: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val extColors = LocalCardinalColors.current
  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = 48.dp)
          .clip(RoundedCornerShape(10.dp))
          .clickable(onClick = onOpenManager)
          .padding(vertical = 4.dp)
          .testTag("settings_downloads_manager_row"),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier =
          Modifier.size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF0EA5E9).copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.Folder,
          contentDescription = null,
          tint = Color(0xFF0EA5E9),
          modifier = Modifier.size(20.dp),
        )
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "مدیریت دانلودها و فایل‌ها",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color = extColors.textPrimary,
        )
        Text(
          text =
            "${Formatters.formatInt(summary.totalDownloadsCount)} فایل دانلودشده • ${Formatters.formatFileSize(summary.totalDownloadsBytes)} (کش تصاویر: ${Formatters.formatFileSize(summary.imageCacheBytes)})",
          style = MaterialTheme.typography.bodySmall,
          color = extColors.textSecondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Icon(
        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = extColors.textDim,
        modifier = Modifier.size(20.dp),
      )
    }

    // 4-color stacked horizontal storage bar
    val total = summary.totalDownloadsBytes.coerceAtLeast(1L).toFloat()
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .height(8.dp)
          .clip(RoundedCornerShape(4.dp))
          .background(extColors.cardBorder.copy(alpha = 0.4f)),
    ) {
      if (summary.totalDownloadsBytes > 0L) {
        if (summary.imageBytes > 0L) {
          Box(
            modifier =
              Modifier.fillMaxHeight()
                .weight((summary.imageBytes / total).coerceAtLeast(0.02f))
                .background(ColorImages)
          )
        }
        if (summary.gifBytes > 0L) {
          Box(
            modifier =
              Modifier.fillMaxHeight()
                .weight((summary.gifBytes / total).coerceAtLeast(0.02f))
                .background(ColorGifs)
          )
        }
        if (summary.voiceBytes > 0L) {
          Box(
            modifier =
              Modifier.fillMaxHeight()
                .weight((summary.voiceBytes / total).coerceAtLeast(0.02f))
                .background(ColorVoices)
          )
        }
        if (summary.videoBytes > 0L) {
          Box(
            modifier =
              Modifier.fillMaxHeight()
                .weight((summary.videoBytes / total).coerceAtLeast(0.02f))
                .background(ColorVideos)
          )
        }
        if (summary.fileBytes > 0L) {
          Box(
            modifier =
              Modifier.fillMaxHeight()
                .weight((summary.fileBytes / total).coerceAtLeast(0.02f))
                .background(ColorFiles)
          )
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      LegendDot(ColorImages, "تصاویر")
      LegendDot(ColorGifs, "گیف‌ها")
      LegendDot(ColorVoices, "وویس")
      LegendDot(ColorVideos, "ویدیو")
      LegendDot(ColorFiles, "فایل")
    }

    if (onOpenDownloadedFiles != null) {
      OutlinedButton(
        onClick = onOpenDownloadedFiles,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("open_downloaded_files_browser_btn"),
      ) {
        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("مشاهده فایل‌های دانلودشده")
      }
    }

    FilledTonalButton(
      onClick = onOpenManager,
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("open_downloads_manager_btn"),
    ) {
      Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(6.dp))
      Text("باز کردن مدیریت فایل‌ها و دانلودها")
    }
  }
}

@Composable
private fun LegendDot(color: Color, label: String) {
  val extColors = LocalCardinalColors.current
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    Box(modifier = Modifier.size(8.dp).background(color, CircleShape))
    Text(text = label, style = MaterialTheme.typography.labelSmall, color = extColors.textSecondary)
  }
}

private enum class DownloadFilterTab(val label: String, val category: DownloadCategory?) {
  ALL("همه", null),
  IMAGE("تصاویر", DownloadCategory.IMAGE),
  GIF("گیف‌ها", DownloadCategory.GIF),
  VOICE("پیام‌های صوتی", DownloadCategory.VOICE),
  VIDEO("ویدیوها", DownloadCategory.VIDEO),
  FILE("سایر فایل‌ها", DownloadCategory.FILE),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsManagerSheet(
  downloadPrefs: DownloadPreferences,
  onSetAutoImagesWifi: (Boolean) -> Unit,
  onSetAutoVoiceWifi: (Boolean) -> Unit,
  onSetAutoMobileData: (Boolean) -> Unit,
  onSetAutoMaxMb: (Int) -> Unit,
  onSetRetentionDays: (Int) -> Unit,
  onSetAutoPlayGifs: (Boolean) -> Unit = {},
  onClearHeavyAvatars: () -> Unit,
  onSummaryChanged: (StorageSummary) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val app = remember(context) { context.applicationContext as CardinalApplication }
  val downloadManager = app.downloadManager
  val voicePlayer = app.voicePlayerManager
  val scope = rememberCoroutineScope()
  val extColors = LocalCardinalColors.current

  val records by downloadManager.recordsFlow.collectAsStateWithLifecycle()
  var summary by remember { mutableStateOf(StorageSummary()) }
  var showFilesBrowser by remember { mutableStateOf(false) }
  var confirmClearAction by remember { mutableStateOf<Pair<String, suspend () -> Unit>?>(null) }

  fun refreshSummary() {
    scope.launch {
      val s = downloadManager.computeStorageSummary(context)
      summary = s
      onSummaryChanged(s)
    }
  }

  LaunchedEffect(records) { refreshSummary() }

  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = extColors.listBackground,
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxWidth().fillMaxHeight(0.9f).navigationBarsPadding(),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "مدیریت دانلودها و حافظه",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = extColors.textPrimary,
          )
          IconButton(onClick = onDismiss) {
            Icon(Icons.Rounded.Close, contentDescription = "بستن")
          }
        }
      }

      // Section A: Storage stats (including GIFs) + image cache
      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CategoryStatCard(
              title = "تصاویر",
              count = summary.imageCount,
              bytes = summary.imageBytes,
              color = ColorImages,
              modifier = Modifier.weight(1f),
            )
            CategoryStatCard(
              title = "گیف‌ها",
              count = summary.gifCount,
              bytes = summary.gifBytes,
              color = ColorGifs,
              modifier = Modifier.weight(1f),
            )
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CategoryStatCard(
              title = "پیام‌های صوتی",
              count = summary.voiceCount,
              bytes = summary.voiceBytes,
              color = ColorVoices,
              modifier = Modifier.weight(1f),
            )
            CategoryStatCard(
              title = "ویدیوها",
              count = summary.videoCount,
              bytes = summary.videoBytes,
              color = ColorVideos,
              modifier = Modifier.weight(1f),
            )
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CategoryStatCard(
              title = "سایر فایل‌ها",
              count = summary.fileCount,
              bytes = summary.fileBytes,
              color = ColorFiles,
              modifier = Modifier.weight(1f),
            )
            CategoryStatCard(
              title = "کش تصاویر",
              count = 0,
              bytes = summary.imageCacheBytes,
              color = extColors.accent,
              showCount = false,
              modifier = Modifier.weight(1f),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = {
                confirmClearAction =
                  "آیا مطمئن هستید که کش تصاویر پاک شود؟" to {
                    downloadManager.clearImageCache(context)
                    onClearHeavyAvatars()
                    refreshSummary()
                    Toast.makeText(context, "کش تصاویر پاک شد.", Toast.LENGTH_SHORT).show()
                  }
              },
              modifier = Modifier.heightIn(min = 48.dp),
            ) {
              Text("پاکسازی کش تصاویر")
            }
            OutlinedButton(
              onClick = {
                confirmClearAction =
                  "آیا همه فایل‌های دانلودشده از حافظه برنامه حذف شوند؟" to {
                    voicePlayer.stop()
                    downloadManager.clearAllDownloads()
                    refreshSummary()
                    Toast.makeText(context, "همه فایل‌های دانلودشده پاک شد.", Toast.LENGTH_SHORT).show()
                  }
              },
              colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
              modifier = Modifier.heightIn(min = 48.dp),
            ) {
              Text("پاکسازی همه دانلودها")
            }
          }
        }
      }

      // Section B: Single clickable entry card opening dedicated DownloadedFilesBrowserSheet
      item {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = extColors.accentSoft,
          border = BorderStroke(0.8.dp, extColors.accent.copy(alpha = 0.35f)),
          modifier =
            Modifier.fillMaxWidth()
              .clickable { showFilesBrowser = true }
              .testTag("downloads_manager_open_browser_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Box(
              modifier =
                Modifier.size(42.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(extColors.accent.copy(alpha = 0.18f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Rounded.FolderOpen,
                contentDescription = null,
                tint = extColors.accent,
                modifier = Modifier.size(22.dp),
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "مشاهده فایل‌های دانلودشده",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = extColors.textPrimary,
              )
              Text(
                text = "${Formatters.formatInt(summary.totalDownloadsCount)} فایل • ${Formatters.formatFileSize(summary.totalDownloadsBytes)}",
                style = MaterialTheme.typography.bodySmall,
                color = extColors.textSecondary,
              )
            }
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
              contentDescription = null,
              tint = extColors.accent,
              modifier = Modifier.size(22.dp),
            )
          }
        }
      }

      // Section C: Auto-download & GIF auto-play settings (always immediately accessible)
      item {
        HorizontalDivider(color = extColors.cardBorder.copy(alpha = 0.6f))
        Spacer(modifier = Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "تنظیمات دانلود درون‌برنامه‌ای",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = extColors.textPrimary,
          )
          TogglePrefRow(
            title = "دانلود خودکار تصاویر روی وای‌فای",
            checked = downloadPrefs.autoDownloadImagesWifi,
            onCheckedChange = onSetAutoImagesWifi,
          )
          TogglePrefRow(
            title = "دانلود خودکار پیام‌های صوتی (وویس) روی وای‌فای",
            checked = downloadPrefs.autoDownloadVoiceWifi,
            onCheckedChange = onSetAutoVoiceWifi,
          )
          TogglePrefRow(
            title = "اجازه دانلود خودکار روی اینترنت همراه",
            checked = downloadPrefs.autoDownloadMobileData,
            onCheckedChange = onSetAutoMobileData,
          )
          TogglePrefRow(
            title = "پخش خودکار گیف‌های دانلودشده (تکرارشونده و بی‌صدا)",
            checked = downloadPrefs.autoPlayGifs,
            onCheckedChange = onSetAutoPlayGifs,
          )
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = "سقف حجم دانلود خودکار",
              style = MaterialTheme.typography.labelLarge,
              color = extColors.textPrimary,
            )
            Row(
              modifier = Modifier.horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              listOf(1, 5, 15, 50).forEach { mb ->
                FilterChip(
                  selected = downloadPrefs.autoDownloadMaxMb == mb,
                  onClick = { onSetAutoMaxMb(mb) },
                  label = { Text("${Formatters.formatInt(mb)} مگابایت") },
                )
              }
            }
          }
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = "نگهداری خودکار فایل‌ها",
              style = MaterialTheme.typography.labelLarge,
              color = extColors.textPrimary,
            )
            Row(
              modifier = Modifier.horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              listOf(0 to "همیشه", 7 to "۷ روز", 30 to "۳۰ روز").forEach { (days, label) ->
                FilterChip(
                  selected = downloadPrefs.retentionDays == days,
                  onClick = {
                    onSetRetentionDays(days)
                    scope.launch {
                      downloadManager.applyRetentionPolicyIfNeeded(days)
                      refreshSummary()
                    }
                  },
                  label = { Text(label) },
                )
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  if (showFilesBrowser) {
    DownloadedFilesBrowserSheet(
      onSummaryChanged = {
        summary = it
        onSummaryChanged(it)
      },
      onDismiss = { showFilesBrowser = false },
    )
  }

  val pendingConfirm = confirmClearAction
  if (pendingConfirm != null) {
    CardinalAlertDialog(
      onDismissRequest = { confirmClearAction = null },
      title = { Text("تایید پاکسازی") },
      text = { Text(pendingConfirm.first) },
      confirmButton = {
        Button(
          onClick = {
            val action = pendingConfirm.second
            confirmClearAction = null
            scope.launch { action() }
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        ) {
          Text("پاک کردن")
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmClearAction = null }) { Text("لغو") }
      },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadedFilesBrowserSheet(
  onSummaryChanged: (StorageSummary) -> Unit = {},
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val app = remember(context) { context.applicationContext as CardinalApplication }
  val downloadManager = app.downloadManager
  val voicePlayer = app.voicePlayerManager
  val scope = rememberCoroutineScope()
  val extColors = LocalCardinalColors.current

  val records by downloadManager.recordsFlow.collectAsStateWithLifecycle()
  val activePlayingVoiceUrl by
    remember(voicePlayer) {
      voicePlayer.state
        .map { if (it.isPlaying) it.activeUrl else null }
        .distinctUntilChanged()
    }.collectAsStateWithLifecycle(
      initialValue = voicePlayer.state.value.takeIf { it.isPlaying }?.activeUrl
    )
  var selectedTab by remember { mutableStateOf(DownloadFilterTab.ALL) }
  var searchQuery by remember { mutableStateOf("") }
  var previewMediaRecord by remember { mutableStateOf<DownloadedFileRecord?>(null) }
  var confirmClearCat by remember { mutableStateOf<DownloadCategory?>(null) }

  fun refreshSummary() {
    scope.launch {
      onSummaryChanged(downloadManager.computeStorageSummary(context))
    }
  }

  val filtered =
    remember(records, selectedTab, searchQuery) {
      val q = searchQuery.trim().lowercase(Locale.US)
      records.filter { rec ->
        (selectedTab.category == null || rec.category == selectedTab.category) &&
          (q.isEmpty() || rec.fileName.lowercase(Locale.US).contains(q))
      }
    }

  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = extColors.listBackground,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .fillMaxHeight(0.94f)
          .navigationBarsPadding()
          .padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "فایل‌های دانلودشده (${Formatters.formatInt(filtered.size)})",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = extColors.textPrimary,
        )
        IconButton(onClick = onDismiss) {
          Icon(Icons.Rounded.Close, contentDescription = "بستن")
        }
      }

      Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        DownloadFilterTab.entries.forEach { tab ->
          FilterChip(
            selected = selectedTab == tab,
            onClick = { selectedTab = tab },
            label = { Text(tab.label) },
          )
        }
      }

      CardinalTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        label = { Text("جستجو بر اساس نام فایل...") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )

      val activeCat = selectedTab.category
      if (activeCat != null && filtered.isNotEmpty()) {
        OutlinedButton(
          onClick = { confirmClearCat = activeCat },
          colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text("پاکسازی دسته ${activeCat.persianLabel}")
        }
      }

      if (filtered.isEmpty()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = extColors.groupedBackground,
          modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Folder,
              contentDescription = null,
              tint = extColors.textDim,
              modifier = Modifier.size(40.dp),
            )
            Text(
              text = "هنوز فایلی در این بخش دانلود نشده است.",
              style = MaterialTheme.typography.bodyMedium,
              color = extColors.textSecondary,
            )
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxWidth().weight(1f),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          contentPadding = PaddingValues(bottom = 16.dp),
        ) {
          items(
            items = filtered,
            key = { it.id },
            contentType = { it.category },
          ) { rec ->
            val isVoicePlaying = activePlayingVoiceUrl == rec.url
            DownloadedFileRow(
              record = rec,
              isPlaying = isVoicePlaying,
              onOpen = {
                when (rec.category) {
                  DownloadCategory.VOICE -> voicePlayer.playLocalRecord(rec)
                  DownloadCategory.IMAGE, DownloadCategory.GIF -> previewMediaRecord = rec
                  else -> downloadManager.openDownloadedFile(context, rec)
                }
              },
              onSave = {
                scope.launch {
                  val res = downloadManager.exportToPublicDeviceStorage(context, rec)
                  val msg = res.getOrElse { it.message ?: "ذخیره فایل ناموفق بود." }
                  Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
              },
              onShare = { downloadManager.shareDownloadedFile(context, rec) },
              onDelete = {
                if (voicePlayer.state.value.activeUrl == rec.url) voicePlayer.stop()
                scope.launch {
                  downloadManager.deleteRecord(rec.id)
                  refreshSummary()
                  Toast.makeText(context, "فایل حذف شد.", Toast.LENGTH_SHORT).show()
                }
              },
            )
          }
        }
      }
    }
  }

  val pendingCat = confirmClearCat
  if (pendingCat != null) {
    CardinalAlertDialog(
      onDismissRequest = { confirmClearCat = null },
      title = { Text("تایید پاکسازی") },
      text = { Text("همه فایل‌های دسته «${pendingCat.persianLabel}» حذف شوند؟") },
      confirmButton = {
        Button(
          onClick = {
            confirmClearCat = null
            scope.launch {
              if (pendingCat == DownloadCategory.VOICE) voicePlayer.stop()
              downloadManager.deleteByCategory(pendingCat)
              refreshSummary()
              Toast.makeText(context, "فایل‌های ${pendingCat.persianLabel} پاک شد.", Toast.LENGTH_SHORT).show()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        ) {
          Text("پاک کردن")
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmClearCat = null }) { Text("لغو") }
      },
    )
  }

  val previewRec = previewMediaRecord
  if (previewRec != null) {
    val isVideoGif =
      previewRec.category == DownloadCategory.GIF &&
        (previewRec.mimeType.startsWith("video/", ignoreCase = true) ||
          previewRec.fileName.endsWith(".mp4", ignoreCase = true) ||
          previewRec.fileName.endsWith(".webm", ignoreCase = true))
    MediaLightboxDialog(
      url = previewRec.url,
      localFilePath = previewRec.localPath,
      title = previewRec.fileName,
      isGif = previewRec.category == DownloadCategory.GIF,
      isVideoGif = isVideoGif,
      onDismiss = { previewMediaRecord = null },
      onCopyLink = {},
      onOpenExternal = { downloadManager.openDownloadedFile(context, previewRec) },
      onSaveToGallery = {
        scope.launch {
          val res = downloadManager.exportToPublicDeviceStorage(context, previewRec)
          val msg = res.getOrElse { it.message ?: "ذخیره فایل ناموفق بود." }
          Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
      },
      onShare = { downloadManager.shareDownloadedFile(context, previewRec) },
    )
  }
}

@Composable
private fun CategoryStatCard(
  title: String,
  count: Int,
  bytes: Long,
  color: Color,
  showCount: Boolean = true,
  modifier: Modifier = Modifier,
) {
  val extColors = LocalCardinalColors.current
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = extColors.groupedBackground,
    border = BorderStroke(0.6.dp, color.copy(alpha = 0.45f)),
    modifier = modifier,
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(modifier = Modifier.size(10.dp).background(color, CircleShape))
        Text(
          text = title,
          style = MaterialTheme.typography.labelLarge,
          color = extColors.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
        text = Formatters.formatFileSize(bytes),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = color,
      )
      if (showCount) {
        Text(
          text = "${Formatters.formatInt(count)} فایل",
          style = MaterialTheme.typography.labelSmall,
          color = extColors.textSecondary,
        )
      }
    }
  }
}

private val downloadRowDateFmt = object : ThreadLocal<SimpleDateFormat>() {
  override fun initialValue(): SimpleDateFormat = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US)
}

@Composable
private fun DownloadedFileRow(
  record: DownloadedFileRecord,
  isPlaying: Boolean,
  onOpen: () -> Unit,
  onSave: () -> Unit,
  onShare: () -> Unit,
  onDelete: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  val dateStr =
    remember(record.downloadedAtMs) {
      val formatted = downloadRowDateFmt.get()?.format(Date(record.downloadedAtMs)).orEmpty()
      Formatters.toPersianDigits(formatted)
    }
  val catColor =
    when (record.category) {
      DownloadCategory.IMAGE -> ColorImages
      DownloadCategory.GIF -> ColorGifs
      DownloadCategory.VOICE -> ColorVoices
      DownloadCategory.VIDEO -> ColorVideos
      DownloadCategory.FILE -> ColorFiles
    }
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = extColors.groupedBackground,
    border = BorderStroke(0.5.dp, extColors.cardBorder),
    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier =
          Modifier.size(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(catColor.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
      ) {
        val ctx = LocalContext.current
        val app = remember(ctx) { ctx.applicationContext as CardinalApplication }
        val localImageFile =
          remember(record.localPath, record.category, app) {
            if (record.category == DownloadCategory.IMAGE && app.downloadManager.isFilePresentFast(record.localPath)) {
              File(record.localPath)
            } else {
              null
            }
          }
        if (localImageFile != null) {
          val thumbReq =
            remember(localImageFile, ctx) {
              ImageRequest.Builder(ctx)
                .data(localImageFile)
                .size(Size(120, 120))
                .precision(Precision.INEXACT)
                .bitmapConfig(Bitmap.Config.RGB_565)
                .crossfade(false)
                .build()
            }
          AsyncImage(
            model = thumbReq,
            contentDescription = record.fileName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        } else if (record.category == DownloadCategory.GIF) {
          Text(
            text = "GIF",
            color = catColor,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
          )
        } else {
          Icon(
            imageVector =
              when (record.category) {
                DownloadCategory.VOICE -> if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.AudioFile
                DownloadCategory.VIDEO -> Icons.Rounded.PlayArrow
                DownloadCategory.IMAGE -> Icons.Rounded.Image
                DownloadCategory.GIF -> Icons.Rounded.Gif
                DownloadCategory.FILE -> Icons.Rounded.Folder
              },
            contentDescription = null,
            tint = catColor,
          )
        }
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = record.fileName,
          style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp),
          color = extColors.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${Formatters.formatFileSize(record.sizeBytes)} • $dateStr",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
          color = extColors.textSecondary,
          maxLines = 1,
        )
      }
      IconButton(onClick = onSave, modifier = Modifier.size(48.dp)) {
        Icon(
          Icons.Rounded.SaveAlt,
          contentDescription = "ذخیره در گوشی",
          tint = extColors.textSecondary,
          modifier = Modifier.size(19.dp),
        )
      }
      IconButton(onClick = onShare, modifier = Modifier.size(48.dp)) {
        Icon(
          Icons.Rounded.Share,
          contentDescription = "اشتراک‌گذاری",
          tint = extColors.textSecondary,
          modifier = Modifier.size(19.dp),
        )
      }
      IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
        Icon(
          Icons.Rounded.Delete,
          contentDescription = "حذف فایل",
          tint = MaterialTheme.colorScheme.error,
          modifier = Modifier.size(19.dp),
        )
      }
    }
  }
}

@Composable
private fun TogglePrefRow(
  title: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  val extColors = LocalCardinalColors.current
  Row(
    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.bodyMedium,
      color = extColors.textPrimary,
      modifier = Modifier.weight(1f),
    )
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
