package com.example.data.media

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.widget.Toast
import com.example.data.model.MediaDto
import com.example.util.Formatters
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class VoicePlaybackState(
  val activeMessageId: Long? = null,
  val activeUrl: String? = null,
  val isPlaying: Boolean = false,
  val isBufferingOrDownloading: Boolean = false,
  val positionMs: Int = 0,
  val durationMs: Int = 0,
  val playbackSpeed: Float = 1.0f,
)

class VoicePlayerManager(
  private val appContext: Context,
  private val downloadManager: CardinalDownloadManager,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

  private var mediaPlayer: MediaPlayer? = null
  private var progressJob: Job? = null
  private var activeDownloadJob: Job? = null
  private var audioFocusRequest: AudioFocusRequest? = null

  private val _state = MutableStateFlow(VoicePlaybackState())
  val state: StateFlow<VoicePlaybackState> = _state.asStateFlow()

  private val focusListener =
    AudioManager.OnAudioFocusChangeListener { focusChange ->
      if (focusChange == AudioManager.AUDIOFOCUS_LOSS ||
        focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
      ) {
        pause()
      }
    }

  fun togglePlayPause(
    messageId: Long,
    media: MediaDto,
    chatTitle: String? = null,
  ) {
    val resolvedUrl = Formatters.resolveMediaUrl(media.url) ?: media.url
    val current = _state.value

    if (current.activeUrl == resolvedUrl && (current.activeMessageId == null || current.activeMessageId == messageId)) {
      if (current.isBufferingOrDownloading) {
        downloadManager.cancelDownload(resolvedUrl)
        stopInternal(keepSpeed = true)
        return
      }
      val mp = mediaPlayer
      if (mp != null) {
        if (current.isPlaying) {
          pause()
        } else {
          if (requestAudioFocus()) {
            applySpeed(mp, current.playbackSpeed)
            runCatching { mp.start() }
            _state.value = current.copy(isPlaying = true)
            startProgressTicker()
          }
        }
        return
      }
    }

    playVoice(messageId, media, resolvedUrl, chatTitle)
  }

  fun playLocalRecord(record: DownloadedFileRecord, messageId: Long = record.id.hashCode().toLong()) {
    val current = _state.value
    if (current.activeUrl == record.url && mediaPlayer != null) {
      if (current.isPlaying) pause()
      else if (requestAudioFocus()) {
        mediaPlayer?.let { mp ->
          applySpeed(mp, current.playbackSpeed)
          runCatching { mp.start() }
        }
        _state.value = current.copy(isPlaying = true)
        startProgressTicker()
      }
      return
    }
    stopInternal(keepSpeed = true)
    startMediaPlayer(File(record.localPath), messageId, record.url, fallbackDurationSec = 0)
  }

  private fun playVoice(
    messageId: Long,
    media: MediaDto,
    resolvedUrl: String,
    chatTitle: String?,
  ) {
    stopInternal(keepSpeed = true)
    val speed = _state.value.playbackSpeed
    val existing = downloadManager.getDownloadedRecord(resolvedUrl)
    if (existing != null && downloadManager.isFilePresentFast(existing.localPath)) {
      startMediaPlayer(File(existing.localPath), messageId, resolvedUrl, media.durationSec ?: 0)
      return
    }

    _state.value =
      VoicePlaybackState(
        activeMessageId = messageId,
        activeUrl = resolvedUrl,
        isPlaying = false,
        isBufferingOrDownloading = true,
        durationMs = (media.durationSec ?: 0) * 1000,
        playbackSpeed = speed,
      )

    activeDownloadJob =
      scope.launch {
        val result =
          downloadManager.download(
            url = resolvedUrl,
            suggestedFileName = media.filename ?: "voice_${messageId}.m4a",
            mimeType = media.mime,
            category = DownloadCategory.VOICE,
            chatTitle = chatTitle,
          )
        if (!isActive || _state.value.activeMessageId != messageId || _state.value.activeUrl != resolvedUrl) {
          return@launch
        }
        when (result) {
          is DownloadState.Completed -> {
            val file = File(result.record.localPath)
            if (file.exists()) {
              startMediaPlayer(file, messageId, resolvedUrl, media.durationSec ?: 0)
            } else {
              _state.value = VoicePlaybackState(playbackSpeed = speed)
            }
          }
          is DownloadState.Failed -> {
            Toast.makeText(appContext, result.message, Toast.LENGTH_SHORT).show()
            _state.value = VoicePlaybackState(playbackSpeed = speed)
          }
          else -> {
            _state.value = VoicePlaybackState(playbackSpeed = speed)
          }
        }
      }
  }

  private fun startMediaPlayer(
    localFile: File,
    messageId: Long,
    resolvedUrl: String,
    fallbackDurationSec: Int,
  ) {
    val speed = _state.value.playbackSpeed
    if (!requestAudioFocus()) {
      _state.value = VoicePlaybackState(playbackSpeed = speed)
      return
    }
    var createdPlayer: MediaPlayer? = null
    runCatching {
      val mp = MediaPlayer()
      createdPlayer = mp
      mediaPlayer = mp
      _state.value =
        VoicePlaybackState(
          activeMessageId = messageId,
          activeUrl = resolvedUrl,
          isPlaying = false,
          isBufferingOrDownloading = true,
          positionMs = 0,
          durationMs = fallbackDurationSec * 1000,
          playbackSpeed = speed,
        )
      mp.setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
          .build()
      )
      mp.setDataSource(localFile.absolutePath)
      mp.setOnCompletionListener {
        if (mediaPlayer === mp) {
          stopInternal(keepSpeed = true)
        }
      }
      mp.setOnErrorListener { _, _, _ ->
        if (mediaPlayer === mp) {
          Toast.makeText(appContext, "پخش این پیام صوتی امکان‌پذیر نشد.", Toast.LENGTH_SHORT).show()
          stopInternal(keepSpeed = true)
        }
        true
      }
      mp.setOnPreparedListener { prepared ->
        if (mediaPlayer !== prepared) return@setOnPreparedListener
        val activeSpeed = _state.value.playbackSpeed
        applySpeed(prepared, activeSpeed)
        runCatching { prepared.start() }.onFailure {
          Toast.makeText(appContext, "پخش پیام صوتی ناموفق بود.", Toast.LENGTH_SHORT).show()
          stopInternal(keepSpeed = true)
          return@setOnPreparedListener
        }
        val dur = runCatching { prepared.duration }.getOrDefault(0).takeIf { it > 0 } ?: (fallbackDurationSec * 1000)
        _state.value =
          VoicePlaybackState(
            activeMessageId = messageId,
            activeUrl = resolvedUrl,
            isPlaying = true,
            isBufferingOrDownloading = false,
            positionMs = 0,
            durationMs = dur,
            playbackSpeed = activeSpeed,
          )
        startProgressTicker()
      }
      mp.prepareAsync()
    }.onFailure {
      createdPlayer?.let { mp ->
        if (mediaPlayer === mp) mediaPlayer = null
        runCatching { mp.reset() }
        runCatching { mp.release() }
      }
      Toast.makeText(appContext, "پخش پیام صوتی ناموفق بود.", Toast.LENGTH_SHORT).show()
      stopInternal(keepSpeed = true)
    }
  }

  fun pause() {
    val mp = mediaPlayer ?: return
    runCatching { if (mp.isPlaying) mp.pause() }
    progressJob?.cancel()
    progressJob = null
    abandonAudioFocus()
    _state.value = _state.value.copy(isPlaying = false, positionMs = runCatching { mp.currentPosition }.getOrDefault(0))
  }

  fun stop() {
    stopInternal(keepSpeed = true)
  }

  fun seekTo(fraction: Float) {
    val mp = mediaPlayer ?: return
    val dur = _state.value.durationMs.takeIf { it > 0 } ?: return
    val target = (dur * fraction.coerceIn(0f, 1f)).toInt()
    runCatching { mp.seekTo(target) }
    _state.value = _state.value.copy(positionMs = target)
  }

  fun cyclePlaybackSpeed() {
    val next =
      when (_state.value.playbackSpeed) {
        1.0f -> 1.5f
        1.5f -> 2.0f
        else -> 1.0f
      }
    mediaPlayer?.let { mp ->
      if (_state.value.isPlaying) {
        applySpeed(mp, next)
      }
    }
    _state.value = _state.value.copy(playbackSpeed = next)
  }

  private fun applySpeed(mp: MediaPlayer, speed: Float) {
    runCatching {
      val params = mp.playbackParams
      params.speed = speed
      mp.playbackParams = params
    }
  }

  private fun startProgressTicker() {
    progressJob?.cancel()
    progressJob =
      scope.launch {
        while (isActive) {
          val mp = mediaPlayer ?: break
          if (!runCatching { mp.isPlaying }.getOrDefault(false)) break
          val pos = runCatching { mp.currentPosition }.getOrDefault(0)
          val cur = _state.value
          val dur = runCatching { mp.duration }.getOrDefault(cur.durationMs).coerceAtLeast(0)
          if (cur.positionMs != pos || cur.durationMs != dur) {
            _state.value = cur.copy(positionMs = pos, durationMs = dur)
          }
          delay(100L)
        }
      }
  }

  private fun stopInternal(keepSpeed: Boolean) {
    activeDownloadJob?.cancel()
    activeDownloadJob = null
    progressJob?.cancel()
    progressJob = null
    val mp = mediaPlayer
    mediaPlayer = null
    if (mp != null) {
      runCatching { if (mp.isPlaying) mp.stop() }
      runCatching { mp.reset() }
      runCatching { mp.release() }
    }
    abandonAudioFocus()
    val speed = if (keepSpeed) _state.value.playbackSpeed else 1.0f
    _state.value = VoicePlaybackState(playbackSpeed = speed)
  }

  private fun requestAudioFocus(): Boolean {
    val am = audioManager ?: return true
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val req =
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
              .build()
          )
          .setOnAudioFocusChangeListener(focusListener)
          .build()
      audioFocusRequest = req
      am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    } else {
      @Suppress("DEPRECATION")
      am.requestAudioFocus(
        focusListener,
        AudioManager.STREAM_MUSIC,
        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT,
      ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }
  }

  private fun abandonAudioFocus() {
    val am = audioManager ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      audioFocusRequest?.let { req -> runCatching { am.abandonAudioFocusRequest(req) } }
      audioFocusRequest = null
    } else {
      @Suppress("DEPRECATION")
      am.abandonAudioFocus(focusListener)
    }
  }
}
