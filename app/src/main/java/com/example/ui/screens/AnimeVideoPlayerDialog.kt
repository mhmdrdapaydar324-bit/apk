package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.core.content.FileProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.example.CardinalApplication
import com.example.ui.theme.PremiumRedMid
import com.example.ui.theme.PremiumRedStart
import kotlinx.coroutines.delay
import java.io.File
import java.io.IOException

private fun formatPlayerDuration(ms: Long): String {
  val totalSec = (ms / 1000L).coerceAtLeast(0L)
  val hrs = totalSec / 3600L
  val min = (totalSec % 3600L) / 60L
  val sec = totalSec % 60L
  return if (hrs > 0) String.format("%d:%02d:%02d", hrs, min, sec)
  else String.format("%02d:%02d", min, sec)
}

/**
 * Intercepts Media3 HLS key requests for `animeninja-key://{idx}` using ONLY
 * official guest keys returned by `/api/vod/{uuid}/key-tokens`. Never bypasses
 * member-only keys (`MEMBER_KEY_REQUIRED`).
 */
@OptIn(UnstableApi::class)
private class AnimeNinjaKeyAwareDataSource(
  private val httpDataSource: DataSource,
  private val guestKeyBytes: Map<Int, ByteArray>,
) : DataSource {
  private var activeDelegate: DataSource = httpDataSource
  private val pendingListeners = mutableListOf<TransferListener>()

  override fun addTransferListener(transferListener: TransferListener) {
    pendingListeners.add(transferListener)
    httpDataSource.addTransferListener(transferListener)
  }

  override fun open(dataSpec: DataSpec): Long {
    val uri = dataSpec.uri
    if (uri.scheme.equals("animeninja-key", ignoreCase = true)) {
      val idx = uri.host?.toIntOrNull()
        ?: uri.path?.trim('/')?.toIntOrNull()
      val keyBytes = if (idx != null) guestKeyBytes[idx] else null
      if (keyBytes != null && keyBytes.size == 16) {
        val memDs = ByteArrayDataSource(keyBytes)
        pendingListeners.forEach { memDs.addTransferListener(it) }
        activeDelegate = memDs
        return memDs.open(dataSpec)
      }
      throw IOException("MEMBER_KEY_REQUIRED")
    }
    activeDelegate = httpDataSource
    return httpDataSource.open(dataSpec)
  }

  override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
    return activeDelegate.read(buffer, offset, length)
  }

  override fun getUri(): Uri? = activeDelegate.uri

  override fun getResponseHeaders(): Map<String, List<String>> = activeDelegate.responseHeaders

  override fun close() {
    activeDelegate.close()
  }
}

private fun hasMemberKeyCause(err: Throwable?): Boolean {
  var cur = err
  var depth = 0
  while (cur != null && depth < 8) {
    if (cur.message?.contains("MEMBER_KEY_REQUIRED") == true) return true
    cur = cur.cause
    depth++
  }
  return false
}

@OptIn(UnstableApi::class)
@Composable
fun AnimeVideoPlayerDialog(
  streamUrl: String,
  title: String,
  isHls: Boolean,
  subtitleUrl: String = "",
  refererUrl: String = "",
  guestKeyBytes: Map<Int, ByteArray> = emptyMap(),
  playbackAccess: String = "full",
  onOpenInWebView: (() -> Unit)? = null,
  onOpenInBrowser: (() -> Unit)? = null,
  onSearchAlternatives: (() -> Unit)? = null,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val activity = remember(context) { context as? Activity }
  var isLandscape by remember { mutableStateOf(false) }
  var showControls by remember { mutableStateOf(true) }
  var isPlaying by remember { mutableStateOf(true) }
  var isBuffering by remember { mutableStateOf(true) }
  var playerError by remember { mutableStateOf<String?>(null) }
  var isMemberKeyError by remember { mutableStateOf(false) }
  var positionMs by remember { mutableLongStateOf(0L) }
  var durationMs by remember { mutableLongStateOf(0L) }
  var playbackSpeed by remember { mutableFloatStateOf(1f) }

  val isLocalFile = remember(streamUrl) {
    streamUrl.startsWith("file://") || streamUrl.startsWith("/")
  }

  var retryNonce by remember(streamUrl) { mutableIntStateOf(0) }
  var stripRefererOnRetry by remember(streamUrl) { mutableStateOf(false) }
  var resumePositionMs by remember(streamUrl) { mutableLongStateOf(0L) }
  val lifecycleOwner = LocalLifecycleOwner.current
  val latestIsLandscape by rememberUpdatedState(isLandscape)

  val isNinjaStream = remember(streamUrl, guestKeyBytes) {
    guestKeyBytes.isNotEmpty() ||
      streamUrl.contains("anime-ninja", ignoreCase = true) ||
      streamUrl.contains("ninjaotaku", ignoreCase = true)
  }

  // Lazy ExoPlayer created only when dialog opens, released immediately on dispose.
  val exoPlayer = remember(streamUrl, isHls, subtitleUrl, refererUrl, guestKeyBytes, retryNonce, stripRefererOnRetry) {
    val lowRam = CardinalApplication.effectiveLowRam
    val loadControl = DefaultLoadControl.Builder()
      .setBufferDurationsMs(
        if (lowRam) 8_000 else 15_000,
        if (lowRam) 22_000 else 45_000,
        1_500,
        3_000,
      )
      .build()

    val derivedRefererOrigin = refererUrl.trim().takeIf { it.startsWith("http", ignoreCase = true) }?.let { raw ->
      runCatching {
        val uri = java.net.URI(raw)
        if (!uri.scheme.isNullOrBlank() && !uri.host.isNullOrBlank()) "${uri.scheme}://${uri.host}/" else ""
      }.getOrDefault("")
    }.orEmpty()

    val effectiveReferer = when {
      stripRefererOnRetry -> ""
      isNinjaStream -> derivedRefererOrigin.ifBlank { "https://watch.anime-ninja.org/" }
      refererUrl.isNotBlank() -> refererUrl.trimEnd('/') + "/"
      else -> ""
    }
    val effectiveOrigin = if (isNinjaStream && effectiveReferer.isNotBlank()) {
      effectiveReferer.trimEnd('/')
    } else ""
    val headers = buildMap<String, String> {
      put("Accept", "*/*")
      if (effectiveReferer.isNotBlank()) {
        put("Referer", effectiveReferer)
      }
      if (effectiveOrigin.isNotBlank()) {
        put("Origin", effectiveOrigin)
      }
    }

    val httpFactory = DefaultHttpDataSource.Factory()
      .setUserAgent("Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36")
      .setAllowCrossProtocolRedirects(true)
      .setConnectTimeoutMs(18_000)
      .setReadTimeoutMs(25_000)
      .setDefaultRequestProperties(headers)

    val dataSourceFactory: DataSource.Factory =
      if (isNinjaStream) {
        DataSource.Factory {
          AnimeNinjaKeyAwareDataSource(httpFactory.createDataSource(), guestKeyBytes)
        }
      } else {
        httpFactory
      }

    val renderersFactory = DefaultRenderersFactory(context)
      .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
      .setEnableDecoderFallback(true)

    val mediaSourceFactory = DefaultMediaSourceFactory(context)
      .setDataSourceFactory(dataSourceFactory)

    ExoPlayer.Builder(context, renderersFactory)
      .setLoadControl(loadControl)
      .setMediaSourceFactory(mediaSourceFactory)
      .build()
      .apply {
        val uri =
          if (isLocalFile && !streamUrl.startsWith("file://")) Uri.fromFile(File(streamUrl))
          else Uri.parse(streamUrl)
        val itemBuilder = MediaItem.Builder().setUri(uri)
        if (!isLocalFile && (isHls || streamUrl.lowercase().contains(".m3u8"))) {
          itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }
        if (!isLocalFile && subtitleUrl.isNotBlank() && subtitleUrl.startsWith("http", true)) {
          val subMime = if (subtitleUrl.substringBefore('?').lowercase().endsWith(".srt")) {
            MimeTypes.APPLICATION_SUBRIP
          } else {
            MimeTypes.TEXT_VTT
          }
          val subConfig = MediaItem.SubtitleConfiguration.Builder(Uri.parse(subtitleUrl))
            .setMimeType(subMime)
            .setLanguage("fa")
            .setLabel("فارسی")
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
          itemBuilder.setSubtitleConfigurations(listOf(subConfig))
        }
        setMediaItem(itemBuilder.build())
        if (resumePositionMs > 0L) {
          seekTo(resumePositionMs)
        }
        playWhenReady = true
        prepare()
      }
  }

  DisposableEffect(activity) {
    activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    onDispose {
      activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
      if (latestIsLandscape) {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
      }
    }
  }

  DisposableEffect(exoPlayer, lifecycleOwner) {
    val lifecycleObserver = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
        runCatching { exoPlayer.pause() }
      }
    }
    lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
    val listener = object : Player.Listener {
      override fun onPlaybackStateChanged(state: Int) {
        isBuffering = state == Player.STATE_BUFFERING
        if (state == Player.STATE_READY) {
          playerError = null
          val d = exoPlayer.duration
          if (d != C.TIME_UNSET && d > 0L) durationMs = d
        }
      }

      override fun onIsPlayingChanged(playing: Boolean) {
        isPlaying = playing
      }

      override fun onPlayerError(error: PlaybackException) {
        val memberKeyReq = hasMemberKeyCause(error) || hasMemberKeyCause(error.cause)
        if (!memberKeyReq &&
          !isNinjaStream &&
          !stripRefererOnRetry &&
          refererUrl.isNotBlank() &&
          (error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED)
        ) {
          // Retry once cleanly without Referer for CDNs that reject cross-site referers
          resumePositionMs = runCatching { exoPlayer.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
          isBuffering = true
          playerError = null
          stripRefererOnRetry = true
          return
        }
        isBuffering = false
        isMemberKeyError = memberKeyReq
        playerError =
          if (memberKeyReq) {
            "پخش مهمان تا نیمه قسمت در دسترس است — برای ادامه می‌توانید ویدیو را در مرورگر باز کنید یا در Animster / Animex / AnimeNub جست‌وجو کنید"
          } else {
            when (error.errorCode) {
              PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
              PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                "اتصال به سرور ویدیو برقرار نشد. اینترنت را بررسی کنید یا از پلیر خارجی استفاده کنید."
              PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
                "لینک ویدیو در حال حاضر در دسترس نیست یا منقضی شده است."
              else ->
                "پخش این فرمت ویدیویی در پلیر داخلی انجام نشد. می‌توانید آن را در مرورگر داخلی یا پلیر خارجی (MX Player / VLC) باز کنید."
            }
          }
      }
    }
    exoPlayer.addListener(listener)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
      exoPlayer.removeListener(listener)
      runCatching { exoPlayer.release() }
    }
  }

  LaunchedEffect(exoPlayer, isPlaying) {
    val pos = exoPlayer.currentPosition
    if (pos >= 0L) positionMs = pos
    val dur = exoPlayer.duration
    if (dur != C.TIME_UNSET && dur > 0L) durationMs = dur
    if (!isPlaying) return@LaunchedEffect
    while (true) {
      delay(400L)
      val curPos = exoPlayer.currentPosition
      if (curPos >= 0L) positionMs = curPos
      val curDur = exoPlayer.duration
      if (curDur != C.TIME_UNSET && curDur > 0L) durationMs = curDur
    }
  }

  fun openExternalPlayer() {
    runCatching {
      val uri =
        if (isLocalFile) {
          val localPath = if (streamUrl.startsWith("file://")) {
            Uri.parse(streamUrl).path.orEmpty()
          } else {
            streamUrl
          }
          val file = File(localPath)
          if (!file.exists()) {
            Toast.makeText(context, "فایل ویدیو روی حافظه یافت نشد.", Toast.LENGTH_SHORT).show()
            return
          }
          FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } else {
          Uri.parse(streamUrl)
        }
      val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "video/*")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
      context.startActivity(Intent.createChooser(intent, "پخش با پلیر خارجی"))
    }.onFailure {
      Toast.makeText(
        context,
        "پخش‌کننده خارجی برای باز کردن این ویدیو یافت نشد.",
        Toast.LENGTH_SHORT,
      ).show()
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
  ) {
    BackHandler(onBack = onDismiss)
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color.Black)
        .clickable(
          interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
          indication = null,
        ) { showControls = !showControls },
    ) {
      AndroidView(
        factory = { ctx ->
          PlayerView(ctx).apply {
            useController = false
            player = exoPlayer
            layoutParams = FrameLayout.LayoutParams(
              ViewGroup.LayoutParams.MATCH_PARENT,
              ViewGroup.LayoutParams.MATCH_PARENT,
            )
          }
        },
        update = { view ->
          if (view.player !== exoPlayer) view.player = exoPlayer
        },
        modifier = Modifier.fillMaxSize(),
      )

      if (isBuffering && playerError == null) {
        CircularProgressIndicator(
          color = PremiumRedStart,
          strokeWidth = 3.dp,
          modifier = Modifier.align(Alignment.Center).size(46.dp),
        )
      }

      if (playerError != null) {
        Surface(
          color = Color(0xE6141720),
          shape = RoundedCornerShape(18.dp),
          modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp).widthIn(max = 420.dp),
        ) {
          Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              Icons.Rounded.ErrorOutline,
              contentDescription = null,
              tint = PremiumRedStart,
              modifier = Modifier.size(38.dp),
            )
            Text(
              text = playerError.orEmpty(),
              color = Color.White,
              style = MaterialTheme.typography.bodyMedium,
              textAlign = TextAlign.Center,
            )
            if (isMemberKeyError) {
              Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                if (onSearchAlternatives != null) {
                  Button(
                    onClick = {
                      onDismiss()
                      onSearchAlternatives()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PremiumRedMid),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("player_search_alternatives_btn"),
                  ) {
                    Text("جست‌وجو در سایت‌های جایگزین", color = Color.White, fontWeight = FontWeight.Bold)
                  }
                }
                if (onOpenInBrowser != null) {
                  OutlinedButton(
                    onClick = {
                      onDismiss()
                      onOpenInBrowser()
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("player_open_browser_btn"),
                  ) {
                    Text("باز کردن در مرورگر", color = Color.White, fontWeight = FontWeight.Bold)
                  }
                }
              }
            } else {
              Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Button(
                  onClick = { openExternalPlayer() },
                  colors = ButtonDefaults.buttonColors(containerColor = PremiumRedMid),
                  modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("player_external_btn"),
                ) {
                  Text("▶ پخش با پلیر خارجی (MX Player / VLC)", color = Color.White, fontWeight = FontWeight.Bold)
                }
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  OutlinedButton(
                    onClick = {
                      playerError = null
                      isBuffering = true
                      stripRefererOnRetry = false
                      retryNonce++
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("player_retry_btn"),
                  ) {
                    Text("↻ تلاش مجدد", color = Color.White)
                  }
                  if (onOpenInWebView != null && !isLocalFile) {
                    OutlinedButton(
                      onClick = {
                        onDismiss()
                        onOpenInWebView()
                      },
                      modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                      Text("مرورگر داخلی", color = Color.White)
                    }
                  }
                }
              }
            }
          }
        }
      }

      if (showControls) {
        // Top overlay bar
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .align(Alignment.TopCenter)
            .background(
              Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent))
            )
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("anime_player_close_button"),
          ) {
            Icon(
              Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "بستن پلیر",
              tint = Color.White,
            )
          }
          Column(
            modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              text = title.ifBlank { "پخش ویدیو" },
              color = Color.White,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (playbackAccess == "preview") {
              Surface(
                color = Color(0x99F59E0B),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.testTag("player_guest_preview_pill"),
              ) {
                Text(
                  text = "پیش‌نمایش مهمان (تا نیمه قسمت)",
                  color = Color.White,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
              }
            }
          }
          IconButton(onClick = { openExternalPlayer() }) {
            Icon(
              Icons.AutoMirrored.Rounded.OpenInNew,
              contentDescription = "باز کردن در پلیر خارجی",
              tint = Color.White,
            )
          }
        }

        // Center transport controls
        if (playerError == null) {
          Row(
            modifier = Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(28.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(52.dp)
                .clip(CircleShape)
                .background(Color(0x80000000))
                .clickable {
                  exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                },
            ) {
              Icon(Icons.Rounded.Replay10, contentDescription = "۱۰ ثانیه عقب", tint = Color.White, modifier = Modifier.size(30.dp))
            }
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(66.dp)
                .clip(CircleShape)
                .background(PremiumRedMid.copy(alpha = 0.9f))
                .clickable {
                  if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                }
                .testTag("anime_player_play_pause"),
            ) {
              Icon(
                if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "توقف" else "پخش",
                tint = Color.White,
                modifier = Modifier.size(38.dp),
              )
            }
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(52.dp)
                .clip(CircleShape)
                .background(Color(0x80000000))
                .clickable {
                  val target = exoPlayer.currentPosition + 10_000L
                  exoPlayer.seekTo(if (durationMs > 0L) target.coerceAtMost(durationMs) else target)
                },
            ) {
              Icon(Icons.Rounded.Forward10, contentDescription = "۱۰ ثانیه جلو", tint = Color.White, modifier = Modifier.size(30.dp))
            }
          }
        }

        // Bottom timeline + speed + orientation
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .align(Alignment.BottomCenter)
              .background(
                Brush.verticalGradient(listOf(Color.Transparent, Color(0xD9000000)))
              )
              .navigationBarsPadding()
              .padding(horizontal = 14.dp, vertical = 10.dp),
          ) {
            Slider(
              value = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f,
              onValueChange = { frac ->
                if (durationMs > 0L) {
                  val next = (frac * durationMs).toLong()
                  positionMs = next
                  exoPlayer.seekTo(next)
                }
              },
              colors = SliderDefaults.colors(
                thumbColor = PremiumRedStart,
                activeTrackColor = PremiumRedStart,
                inactiveTrackColor = Color.White.copy(alpha = 0.3f),
              ),
              modifier = Modifier.fillMaxWidth(),
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "${formatPlayerDuration(positionMs)} / ${formatPlayerDuration(durationMs)}",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
              )
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Surface(
                  color = Color.White.copy(alpha = 0.16f),
                  shape = RoundedCornerShape(999.dp),
                  modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable {
                      val speeds = listOf(1f, 1.25f, 1.5f, 2f)
                      val nextIdx = (speeds.indexOf(playbackSpeed) + 1) % speeds.size
                      playbackSpeed = speeds[nextIdx]
                      exoPlayer.setPlaybackSpeed(playbackSpeed)
                    },
                ) {
                  Text(
                    text = "${if (playbackSpeed % 1f == 0f) playbackSpeed.toInt() else playbackSpeed}x",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                  )
                }
                IconButton(
                  onClick = {
                    val next = !isLandscape
                    isLandscape = next
                    activity?.requestedOrientation =
                      if (next) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                      else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                  },
                ) {
                  Icon(
                    if (isLandscape) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                    contentDescription = "چرخش تمام‌صفحه",
                    tint = Color.White,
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
