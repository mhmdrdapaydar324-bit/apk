package com.example.data.media

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import java.io.File
import kotlin.math.roundToInt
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

data class VoiceRecordingUiState(
  val isRecording: Boolean = false,
  val elapsedSec: Int = 0,
  val liveAmplitude: Int = 12,
  val recentBars: List<Int> = emptyList(),
)

data class RecordedVoiceFile(
  val file: File,
  val durationSec: Int,
  val waveform: List<Int>,
)

sealed interface VoiceStopResult {
  data class Ready(val voice: RecordedVoiceFile) : VoiceStopResult
  data class Error(val message: String) : VoiceStopResult
}

class VoiceRecorderManager(private val context: Context) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var recorder: MediaRecorder? = null
  private var outputFile: File? = null
  private var startElapsedMs: Long = 0L
  private var samplerJob: Job? = null
  private val rawAmplitudes = ArrayList<Int>(256)

  private val _state = MutableStateFlow(VoiceRecordingUiState())
  val state: StateFlow<VoiceRecordingUiState> = _state.asStateFlow()

  var onAutoStopped: ((VoiceStopResult) -> Unit)? = null

  fun start(): Result<Unit> {
    if (_state.value.isRecording) {
      return Result.success(Unit)
    }
    return runCatching {
      val tempDir = File(context.cacheDir, "cardinal_temp").apply { mkdirs() }
      val file = File(tempDir, "voice_${System.currentTimeMillis()}.m4a")
      val mr =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context)
        else @Suppress("DEPRECATION") MediaRecorder()

      mr.setAudioSource(MediaRecorder.AudioSource.MIC)
      mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
      mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
      mr.setAudioSamplingRate(44100)
      mr.setAudioEncodingBitRate(64000)
      mr.setAudioChannels(1)
      mr.setOutputFile(file.absolutePath)
      mr.prepare()
      mr.start()

      recorder = mr
      outputFile = file
      startElapsedMs = SystemClock.elapsedRealtime()
      rawAmplitudes.clear()
      _state.value =
        VoiceRecordingUiState(
          isRecording = true,
          elapsedSec = 0,
          liveAmplitude = 15,
          recentBars = emptyList(),
        )

      samplerJob?.cancel()
      samplerJob =
        scope.launch {
          while (isActive && recorder != null) {
            delay(120L)
            val current = recorder ?: break
            val ampRaw = runCatching { current.maxAmplitude }.getOrDefault(0)
            val norm = normalizeAmplitude(ampRaw)
            rawAmplitudes.add(norm)
            val elapsedSec = ((SystemClock.elapsedRealtime() - startElapsedMs) / 1000L).toInt()
            val tail =
              if (rawAmplitudes.size <= 9) rawAmplitudes.toList()
              else rawAmplitudes.subList(rawAmplitudes.size - 9, rawAmplitudes.size).toList()
            _state.value =
              VoiceRecordingUiState(
                isRecording = true,
                elapsedSec = elapsedSec,
                liveAmplitude = norm,
                recentBars = tail,
              )
            if (elapsedSec >= MAX_DURATION_SEC) {
              val result = stopAndCollect()
              onAutoStopped?.invoke(result)
              break
            }
          }
        }
    }.onFailure {
      cleanupRecorderAndFile(deleteFile = true)
    }
  }

  fun stopAndCollect(): VoiceStopResult {
    samplerJob?.cancel()
    samplerJob = null
    val file = outputFile
    val elapsedMs = SystemClock.elapsedRealtime() - startElapsedMs
    val mr = recorder
    recorder = null
    outputFile = null

    val stoppedCleanly =
      if (mr != null) {
        val ok = runCatching { mr.stop() }.isSuccess
        runCatching { mr.reset() }
        runCatching { mr.release() }
        ok
      } else {
        false
      }

    val waveform = downsampleWaveform(rawAmplitudes, TARGET_WAVEFORM_BARS)
    rawAmplitudes.clear()
    _state.value = VoiceRecordingUiState()

    val durationSec = (elapsedMs / 1000.0).roundToInt().coerceAtLeast(0)
    if (!stoppedCleanly || file == null || !file.exists() || elapsedMs < 900L || file.length() < 512L) {
      runCatching { file?.delete() }
      return VoiceStopResult.Error("زمان ضبط پیام صوتی بسیار کوتاه بود.")
    }

    return VoiceStopResult.Ready(
      RecordedVoiceFile(
        file = file,
        durationSec = durationSec.coerceAtLeast(1),
        waveform = waveform,
      )
    )
  }

  fun cancel() {
    cleanupRecorderAndFile(deleteFile = true)
  }

  private fun cleanupRecorderAndFile(deleteFile: Boolean) {
    samplerJob?.cancel()
    samplerJob = null
    val mr = recorder
    recorder = null
    if (mr != null) {
      runCatching { mr.stop() }
      runCatching { mr.reset() }
      runCatching { mr.release() }
    }
    if (deleteFile) {
      runCatching { outputFile?.delete() }
    }
    outputFile = null
    rawAmplitudes.clear()
    _state.value = VoiceRecordingUiState()
  }

  private fun normalizeAmplitude(raw: Int): Int {
    if (raw <= 0) return 10
    val ratio = (raw.toFloat() / 22000f).coerceIn(0f, 1f)
    // Gentle sqrt curve makes quiet speech clearly visible on waveform bars.
    val curved = kotlin.math.sqrt(ratio.toDouble()).toFloat()
    return (10 + (curved * 90f).roundToInt()).coerceIn(10, 100)
  }

  private fun downsampleWaveform(samples: List<Int>, targetBars: Int): List<Int> {
    if (samples.isEmpty()) {
      return List(targetBars) { idx -> 20 + ((idx * 17) % 45) }
    }
    if (samples.size == targetBars) return samples.toList()
    if (samples.size < targetBars) {
      return List(targetBars) { i ->
        val srcIdx = ((i.toFloat() / (targetBars - 1).coerceAtLeast(1)) * (samples.size - 1)).roundToInt()
        samples[srcIdx.coerceIn(0, samples.lastIndex)]
      }
    }
    val step = samples.size.toFloat() / targetBars.toFloat()
    return List(targetBars) { i ->
      val start = (i * step).toInt().coerceIn(0, samples.lastIndex)
      val end = ((i + 1) * step).toInt().coerceIn(start + 1, samples.size)
      var sum = 0
      var peak = 0
      for (j in start until end) {
        val v = samples[j]
        sum += v
        if (v > peak) peak = v
      }
      val avg = sum / (end - start)
      ((avg * 0.6f) + (peak * 0.4f)).roundToInt().coerceIn(10, 100)
    }
  }

  companion object {
    const val TARGET_WAVEFORM_BARS = 28
    const val MAX_DURATION_SEC = 300 // 5 minutes
  }
}
