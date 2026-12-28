package com.example.ui.components

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.CardinalApplication
import com.example.data.local.DownloadPreferences
import com.example.data.media.*
import com.example.data.model.MediaDto
import com.example.ui.theme.LocalCardinalColors
import com.example.util.Formatters
import com.example.util.NetworkPolicyHelper
import com.example.util.rememberCardinalNetworkType
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private val DEFAULT_WAVEFORM: List<Int> =
  listOf(22, 35, 58, 42, 75, 62, 38, 84, 52, 40, 68, 90, 56, 30, 48, 72, 60, 44, 80, 50, 34, 66, 78, 46, 28, 54, 40, 24)

@Composable
fun VoiceMessageCard(
  messageId: Long,
  media: MediaDto,
  isInOutgoingBubble: Boolean,
  textColor: Color,
  metaColor: Color,
  chatTitle: String? = null,
  modifier: Modifier = Modifier,
  downloadPrefsOverride: DownloadPreferences? = null,
  useHoistedState: Boolean = false,
) {
  val context = LocalContext.current
  val app = remember(context) { context.applicationContext as CardinalApplication }
  val downloadManager = app.downloadManager
  val voicePlayer = app.voicePlayerManager
  val scope = rememberCoroutineScope()
  val extColors = LocalCardinalColors.current

  val safeUrl = remember(media.url) { Formatters.resolveMediaUrl(media.url) ?: media.url }
  val taskState by
    remember(safeUrl, downloadManager) {
      downloadManager.activeTasksFlow.map { it[safeUrl] }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = downloadManager.activeTasksFlow.value[safeUrl])
  val downloadedRecordState by
    remember(safeUrl, downloadManager) {
      downloadManager.observeRecord(safeUrl)
    }.collectAsStateWithLifecycle(initialValue = downloadManager.getDownloadedRecord(safeUrl))
  val downloadedRecord = downloadedRecordState
  val playback by
    remember(safeUrl, messageId, voicePlayer) {
      voicePlayer.state
        .map { st ->
          if (st.activeUrl == safeUrl && (st.activeMessageId == null || st.activeMessageId == messageId)) st
          else null
        }
        .distinctUntilChanged()
    }.collectAsStateWithLifecycle(
      initialValue =
        voicePlayer.state.value.takeIf { st ->
          st.activeUrl == safeUrl && (st.activeMessageId == null || st.activeMessageId == messageId)
        }
    )

  val isDownloading = taskState is DownloadState.Downloading
  val downloadProgress = (taskState as? DownloadState.Downloading)?.progress ?: 0f
  val downloadPrefs: DownloadPreferences =
    if (useHoistedState) {
      downloadPrefsOverride ?: DownloadPreferences()
    } else {
      val prefs by
        app.repository.prefs.downloadPreferencesFlow.collectAsStateWithLifecycle(
          initialValue = DownloadPreferences()
        )
      prefs
    }
  val networkType by rememberCardinalNetworkType()
  LaunchedEffect(safeUrl, downloadedRecord?.localPath, isDownloading, taskState, downloadPrefs, networkType) {
    val alreadyFailed = taskState is DownloadState.Failed
    if (
      downloadedRecord == null &&
        !isDownloading &&
        !alreadyFailed &&
        NetworkPolicyHelper.shouldAutoDownloadVoice(downloadPrefs, networkType, media.sizeBytes)
    ) {
      downloadManager.download(
        url = safeUrl,
        suggestedFileName = media.filename,
        mimeType = media.mime,
        category = DownloadCategory.VOICE,
        chatTitle = chatTitle,
      )
    }
  }

  val isThisActive = playback != null
  val isPlayingThis = playback?.isPlaying == true
  val isBufferingThis = playback?.isBufferingOrDownloading == true

  val waveform =
    remember(media.waveform) {
      val raw = media.waveform
      if (raw.isNullOrEmpty()) DEFAULT_WAVEFORM
      else if (raw.size == 28) raw
      else List(28) { i ->
        val idx = ((i.toFloat() / 27f) * (raw.size - 1)).toInt().coerceIn(0, raw.lastIndex)
        raw[idx].coerceIn(10, 100)
      }
    }

  val activePlayback = playback
  val totalDurationMs =
    when {
      activePlayback != null && activePlayback.durationMs > 0 -> activePlayback.durationMs
      media.durationSec != null && media.durationSec > 0 -> media.durationSec * 1000
      else -> 0
    }
  val progressFraction =
    if (activePlayback != null && totalDurationMs > 0) {
      (activePlayback.positionMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

  val accentTint =
    if (isInOutgoingBubble) {
      if (extColors.isDark) Color(0xFF7DD3FC) else extColors.accent
    } else {
      extColors.accent
    }
  val buttonBg =
    if (isInOutgoingBubble) textColor.copy(alpha = 0.16f) else extColors.accent.copy(alpha = 0.16f)
  val inactiveWaveColor =
    if (isInOutgoingBubble) textColor.copy(alpha = 0.30f) else metaColor.copy(alpha = 0.38f)

  var showMenu by remember { mutableStateOf(false) }

  Row(
    modifier = modifier.widthIn(min = 216.dp, max = 280.dp).padding(vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // Circular Play / Pause / Download / Cancel button
    Box(
      modifier =
        Modifier.size(44.dp)
          .clip(CircleShape)
          .background(buttonBg)
          .clickable {
            when {
              isDownloading || isBufferingThis -> {
                downloadManager.cancelDownload(safeUrl)
                if (isBufferingThis) voicePlayer.stop()
              }
              else -> voicePlayer.togglePlayPause(messageId, media, chatTitle)
            }
          }
          .testTag("voice_play_button_$messageId"),
      contentAlignment = Alignment.Center,
    ) {
      if (isDownloading || isBufferingThis) {
        if (downloadProgress > 0.02f) {
          CircularProgressIndicator(
            progress = { downloadProgress },
            color = accentTint,
            trackColor = accentTint.copy(alpha = 0.22f),
            strokeWidth = 2.5.dp,
            modifier = Modifier.size(38.dp),
          )
        } else {
          CircularProgressIndicator(
            color = accentTint,
            strokeWidth = 2.5.dp,
            modifier = Modifier.size(36.dp),
          )
        }
        Icon(
          imageVector = Icons.Rounded.Close,
          contentDescription = "لغو دانلود پیام صوتی",
          tint = accentTint,
          modifier = Modifier.size(18.dp),
        )
      } else {
        Icon(
          imageVector =
            when {
              downloadedRecord == null -> Icons.Rounded.Download
              isPlayingThis -> Icons.Rounded.Pause
              else -> Icons.Rounded.PlayArrow
            },
          contentDescription =
            when {
              downloadedRecord == null -> "دانلود و پخش پیام صوتی"
              isPlayingThis -> "توقف"
              else -> "پخش پیام صوتی"
            },
          tint = if (isInOutgoingBubble) textColor else accentTint,
          modifier = Modifier.size(24.dp),
        )
      }
    }

    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      // Single Canvas waveform for zero extra Composable overhead during scroll.
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Canvas(
          modifier =
            Modifier.fillMaxWidth()
              .height(26.dp)
              .pointerInput(isThisActive, totalDurationMs) {
                detectTapGestures { offset ->
                  if (isThisActive && totalDurationMs > 0 && size.width > 0) {
                    voicePlayer.seekTo((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                  } else {
                    voicePlayer.togglePlayPause(messageId, media, chatTitle)
                  }
                }
              }
              .pointerInput(isThisActive, totalDurationMs) {
                detectHorizontalDragGestures { change, _ ->
                  if (isThisActive && totalDurationMs > 0 && size.width > 0) {
                    change.consume()
                    voicePlayer.seekTo((change.position.x / size.width.toFloat()).coerceIn(0f, 1f))
                  }
                }
              }
        ) {
          val count = waveform.size
          val gap = 2.dp.toPx()
          val totalGap = gap * (count - 1)
          val barWidth = ((size.width - totalGap) / count.toFloat()).coerceAtLeast(1.5.dp.toPx())
          val maxH = size.height
          val corner = CornerRadius(barWidth / 2f, barWidth / 2f)
          for (i in 0 until count) {
            val amp = (waveform[i].coerceIn(10, 100) / 100f)
            val barH = (maxH * (0.20f + 0.80f * amp)).coerceAtLeast(3.dp.toPx())
            val x = i * (barWidth + gap)
            val y = (maxH - barH) / 2f
            val barFrac = (i + 0.5f) / count.toFloat()
            val color = if (barFrac <= progressFraction) accentTint else inactiveWaveColor
            drawRoundRect(
              color = color,
              topLeft = Offset(x, y),
              size = Size(barWidth, barH),
              cornerRadius = corner,
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        val timeLabel =
          when {
            isDownloading || isBufferingThis ->
              if (downloadProgress > 0f) "در حال دانلود ${Formatters.formatInt((downloadProgress * 100).toInt())}٪"
              else "در حال آماده‌سازی..."
            activePlayback != null && totalDurationMs > 0 ->
              "${Formatters.formatDurationMs(activePlayback.positionMs)} / ${Formatters.formatDurationMs(totalDurationMs)}"
            media.durationSec != null && media.durationSec > 0 ->
              Formatters.formatDuration(media.durationSec)
            else -> "پیام صوتی"
          }
        Text(
          text = timeLabel,
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
          color = metaColor,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val sizeStr = Formatters.formatBytes(downloadedRecord?.sizeBytes ?: media.sizeBytes)
        if (sizeStr.isNotEmpty() && !isDownloading && !isBufferingThis) {
          Text(
            text = "• $sizeStr",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
            color = metaColor.copy(alpha = 0.85f),
            maxLines = 1,
          )
        }
        Spacer(modifier = Modifier.weight(1f))
        val activePlayback = playback
        if (activePlayback != null && !isBufferingThis) {
          val speedText =
            when (activePlayback.playbackSpeed) {
              1.5f -> "1.5x"
              2.0f -> "2x"
              else -> "1x"
            }
          Surface(
            onClick = { voicePlayer.cyclePlaybackSpeed() },
            color = accentTint.copy(alpha = 0.18f),
            shape = RoundedCornerShape(6.dp),
          ) {
            Text(
              text = speedText,
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
              fontWeight = FontWeight.Bold,
              color = if (isInOutgoingBubble) textColor else accentTint,
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
            )
          }
        }
        if (downloadedRecord != null) {
          Box {
            Icon(
              imageVector = Icons.Rounded.MoreVert,
              contentDescription = "گزینه‌های پیام صوتی",
              tint = metaColor,
              modifier =
                Modifier.size(20.dp)
                  .clip(CircleShape)
                  .clickable { showMenu = true },
            )
            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
              DropdownMenuItem(
                text = { Text("ذخیره در پوشه Downloads") },
                leadingIcon = { Icon(Icons.Rounded.SaveAlt, contentDescription = null) },
                onClick = {
                  showMenu = false
                  scope.launch {
                    val res = downloadManager.exportToPublicDeviceStorage(context, downloadedRecord)
                    val msg = res.getOrElse { it.message ?: "ذخیره فایل ناموفق بود." }
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                  }
                },
              )
              DropdownMenuItem(
                text = { Text("اشتراک‌گذاری") },
                leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                onClick = {
                  showMenu = false
                  downloadManager.shareDownloadedFile(context, downloadedRecord)
                },
              )
              DropdownMenuItem(
                text = { Text("حذف فایل دانلودشده", color = MaterialTheme.colorScheme.error) },
                leadingIcon = {
                  Icon(
                    Icons.Rounded.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                  )
                },
                onClick = {
                  showMenu = false
                  if (isThisActive) voicePlayer.stop()
                  scope.launch {
                    downloadManager.deleteRecord(downloadedRecord.id)
                    Toast.makeText(context, "فایل صوتی از حافظه حذف شد.", Toast.LENGTH_SHORT).show()
                  }
                },
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun VoiceRecordingComposerBar(
  recState: VoiceRecordingUiState,
  isUploading: Boolean,
  uploadProgress: Float,
  sendFabColor: Color,
  onSendClick: () -> Unit,
  onCancelClick: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  val dotAlpha =
    if (com.example.CardinalApplication.effectiveUltraLowEnd) {
      1f
    } else {
      val pulseTransition = rememberInfiniteTransition(label = "voicePulse")
      val animated by
        pulseTransition.animateFloat(
          initialValue = 1f,
          targetValue = 0.25f,
          animationSpec = infiniteRepeatable(animation = tween(650), repeatMode = RepeatMode.Reverse),
          label = "voiceDotAlpha",
        )
      animated
    }

  HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .background(extColors.topBarBackground)
        .padding(horizontal = 8.dp, vertical = 7.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // Start (Right in RTL): Send voice / upload progress circular button
    Box(
      modifier =
        Modifier.size(44.dp)
          .clip(CircleShape)
          .background(sendFabColor)
          .clickable(enabled = !isUploading, onClick = onSendClick)
          .testTag("voice_send_button"),
      contentAlignment = Alignment.Center,
    ) {
      if (isUploading) {
        CircularProgressIndicator(
          progress = { uploadProgress.coerceIn(0f, 1f) },
          color = Color.White,
          trackColor = Color.White.copy(alpha = 0.28f),
          strokeWidth = 2.5.dp,
          modifier = Modifier.size(30.dp),
        )
      } else {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.Send,
            contentDescription = "ارسال پیام صوتی",
            tint = Color.White,
            modifier = Modifier.size(20.dp),
          )
        }
      }
    }

    // Center: pulsing dot + timer + live mini waveform OR uploading text
    Row(
      modifier =
        Modifier.weight(1f)
          .height(40.dp)
          .clip(RoundedCornerShape(20.dp))
          .background(if (extColors.isDark) Color(0xFF1D2432) else Color(0xFFF1F5F9))
          .padding(horizontal = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (isUploading) {
        val pct = (uploadProgress.coerceIn(0f, 1f) * 100f).toInt()
        Text(
          text = "در حال ارسال پیام صوتی... ${Formatters.formatInt(pct)}٪",
          style = MaterialTheme.typography.labelMedium,
          color = extColors.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
      } else {
        Box(
          modifier =
            Modifier.size(10.dp)
              .graphicsLayer { alpha = dotAlpha }
              .background(Color(0xFFEF4444), CircleShape)
        )
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
          Text(
            text = Formatters.formatDuration(recState.elapsedSec),
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp),
            fontWeight = FontWeight.SemiBold,
            color = extColors.textPrimary,
          )
        }
        val bars = if (recState.recentBars.isEmpty()) listOf(18, 28, 22, 34, 24) else recState.recentBars
        Canvas(modifier = Modifier.weight(1f).height(20.dp)) {
          val n = bars.size.coerceAtMost(9)
          val gap = 3.dp.toPx()
          val w = 3.dp.toPx()
          val startX = (size.width - (n * w + (n - 1) * gap)).coerceAtLeast(0f) / 2f
          for (i in 0 until n) {
            val amp = bars[bars.size - n + i].coerceIn(10, 100) / 100f
            val h = (size.height * (0.2f + 0.8f * amp)).coerceAtLeast(3.dp.toPx())
            drawRoundRect(
              color = sendFabColor.copy(alpha = 0.88f),
              topLeft = Offset(startX + i * (w + gap), (size.height - h) / 2f),
              size = Size(w, h),
              cornerRadius = CornerRadius(w / 2f, w / 2f),
            )
          }
        }
      }
    }

    // End (Left in RTL): Cancel button
    TextButton(
      onClick = onCancelClick,
      colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFEF4444)),
      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
      modifier = Modifier.heightIn(min = 44.dp).testTag("voice_cancel_button"),
    ) {
      Icon(
        imageVector = Icons.Rounded.Delete,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(4.dp))
      Text("لغو", fontWeight = FontWeight.SemiBold)
    }
  }
}

