package com.example.call

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import com.example.data.model.CallDetailDto
import com.example.data.model.CallParticipantDto
import com.example.data.model.CallSignalDto
import com.example.data.model.CallSummaryDto
import com.example.data.model.IceServerDto
import com.example.data.model.UpdateCallStateRequest
import com.example.data.remote.ApiResult
import com.example.data.repository.CardinalRepository
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera1Enumerator
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraEnumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.audio.JavaAudioDeviceModule
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SoftwareVideoDecoderFactory
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoCodecInfo
import org.webrtc.VideoDecoder
import org.webrtc.VideoDecoderFactory
import org.webrtc.VideoDecoderFallback
import org.webrtc.VideoSource
import org.webrtc.VideoTrack

enum class CallPhase {
  IDLE,
  RINGING_OUTGOING,
  RINGING_INCOMING,
  CONNECTING,
  ACTIVE,
  ENDED,
}

@Immutable
data class ActiveCallUiState(
  val phase: CallPhase = CallPhase.IDLE,
  val callId: Long = 0L,
  val chatId: Long = 0L,
  val chatTitle: String = "",
  val chatType: String = "private",
  val chatAvatarUrl: String? = null,
  val callType: String = "voice",
  val isAdmin: Boolean = false,
  val canSpeak: Boolean = true,
  val isMuted: Boolean = false,
  val isVideoOn: Boolean = false,
  val isSpeakerOn: Boolean = false,
  val handRaised: Boolean = false,
  val isMinimized: Boolean = false,
  val isFrontCamera: Boolean = true,
  val initiatorId: Long = 0L,
  val initiatorName: String = "",
  val participants: List<CallParticipantDto> = emptyList(),
  val durationSec: Long = 0L,
  val errorMessage: String? = null,
  val connectedPeerCount: Int = 0,
  val localVideoTrackVersion: Int = 0,
  val remoteVideoTracksVersion: Int = 0,
  val myUserId: Long = 0L,
  val activeChatCalls: Map<Long, CallSummaryDto> = emptyMap(),
) {
  val isInCall: Boolean
    get() =
      phase == CallPhase.RINGING_OUTGOING ||
        phase == CallPhase.CONNECTING ||
        phase == CallPhase.ACTIVE

  val hasIncoming: Boolean
    get() = phase == CallPhase.RINGING_INCOMING && callId > 0L

  val isGroupOrChannel: Boolean
    get() = chatType == "group" || chatType == "channel"
}

class CardinalCallManager(
  private val appContext: Context,
  private val repo: CardinalRepository,
) {
  private val tag = "CardinalCallManager"
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val _state = MutableStateFlow(ActiveCallUiState())
  val state: StateFlow<ActiveCallUiState> = _state.asStateFlow()

  private val _durationSec = MutableStateFlow(0L)
  val durationSec: StateFlow<Long> = _durationSec.asStateFlow()

  private var eglBaseInstance: EglBase? = null
  private var factory: PeerConnectionFactory? = null
  private var surfaceTextureHelper: SurfaceTextureHelper? = null
  private var audioSource: AudioSource? = null
  private var localAudioTrack: AudioTrack? = null
  private var videoSource: VideoSource? = null
  private var localVideoTrack: VideoTrack? = null
  private var cameraCapturer: CameraVideoCapturer? = null

  private var audioDeviceModule: JavaAudioDeviceModule? = null

  private val peerConnections = ConcurrentHashMap<Long, PeerConnection>()
  private val pendingIceCandidates = ConcurrentHashMap<Long, MutableList<IceCandidate>>()
  private val remoteVideoTracks = ConcurrentHashMap<Long, VideoTrack>()
  private val makingOffer = ConcurrentHashMap<Long, Boolean>()
  private val pendingRenegotiate = ConcurrentHashMap<Long, Boolean>()
  private val ignoreOffer = ConcurrentHashMap<Long, Boolean>()
  private val iceRestartAttempts = ConcurrentHashMap<Long, Int>()
  private val iceRestartJobs = ConcurrentHashMap<Long, Job>()
  private val iceServersCache = mutableListOf<PeerConnection.IceServer>()
  @Volatile private var isVideoCapturing: Boolean = false

  private var pollJob: Job? = null
  private var timerJob: Job? = null
  private var latestSignalId: Long = 0L
  private var myUserId: Long = 0L
  private var dismissedIncomingCallId: Long = 0L
  private var ringtone: Ringtone? = null
  private var audioFocusRequest: AudioFocusRequest? = null
  private var hasSavedAudioState = false
  private var prevAudioMode = AudioManager.MODE_NORMAL
  private var prevSpeakerphoneOn = false
  private var prevMicrophoneMute = false
  private val audioManager by lazy {
    appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
  }

  private var webrtcInitialized = false
  private val sdpAptRegex = Regex("apt=(\\d+)")

  private fun List<CallParticipantDto>.onlyJoined(): List<CallParticipantDto> =
    filter { it.state.equals("joined", ignoreCase = true) }

  fun getEglBaseContext(): EglBase.Context? = eglBaseInstance?.eglBaseContext

  fun getLocalVideoTrack(): VideoTrack? = localVideoTrack

  fun getRemoteVideoTrack(userId: Long): VideoTrack? = remoteVideoTracks[userId]

  fun getFirstRemoteVideoTrack(): VideoTrack? = remoteVideoTracks.values.firstOrNull()

  fun onSyncSnapshot(incomingCall: CallSummaryDto?, activeChatCalls: Map<Long, CallSummaryDto>) {
    var shouldStartRingtone = false
    var shouldStopRingtone = false
    _state.update { current ->
      shouldStartRingtone = false
      shouldStopRingtone = false
      var next =
        if (current.activeChatCalls == activeChatCalls) current
        else current.copy(activeChatCalls = activeChatCalls)
      if (current.phase == CallPhase.IDLE) {
        if (incomingCall != null && incomingCall.id != dismissedIncomingCallId) {
          shouldStartRingtone = true
          next =
            next.copy(
              phase = CallPhase.RINGING_INCOMING,
              callId = incomingCall.id,
              chatId = incomingCall.chatId,
              chatTitle = incomingCall.chatTitle.ifBlank { incomingCall.initiatorName },
              chatType = incomingCall.chatType,
              chatAvatarUrl = incomingCall.chatAvatarUrl ?: incomingCall.initiatorAvatarUrl,
              callType = incomingCall.callType,
              initiatorId = incomingCall.initiatorId,
              initiatorName = incomingCall.initiatorName,
              errorMessage = null,
            )
        }
      } else if (current.phase == CallPhase.RINGING_INCOMING) {
        if (incomingCall == null || incomingCall.id != current.callId) {
          shouldStopRingtone = true
          next =
            next.copy(
              phase = CallPhase.IDLE,
              callId = 0L,
              chatId = 0L,
              errorMessage = null,
            )
        }
      }
      next
    }
    if (shouldStartRingtone) startRingtone()
    else if (shouldStopRingtone) stopRingtone()
  }

  fun startCall(
    chatId: Long,
    chatTitle: String,
    chatType: String,
    chatAvatarUrl: String?,
    callType: String,
  ) {
    if (_state.value.isInCall) {
      if (_state.value.chatId == chatId) {
        setMinimized(false)
        return
      }
      leaveCall(endForAll = false)
    }
    scope.launch {
      stopRingtone()
      myUserId = repo.prefs.getUserId() ?: 0L
      val wantVideo = callType == "video"
      _state.update {
        ActiveCallUiState(
          phase = CallPhase.CONNECTING,
          chatId = chatId,
          chatTitle = chatTitle,
          chatType = chatType,
          chatAvatarUrl = chatAvatarUrl,
          callType = callType,
          isVideoOn = wantVideo,
          isSpeakerOn = wantVideo || chatType != "private",
          activeChatCalls = it.activeChatCalls,
        )
      }
      when (val res = repo.startCall(chatId, callType)) {
        is ApiResult.Success -> {
          val detail = res.data.call
          if (detail != null) {
            enterCallWithDetail(detail, wantVideo = wantVideo, startMuted = false)
          } else {
            val summary = res.data.callSummary
            if (summary != null) {
              joinCall(
                callId = summary.id,
                chatId = summary.chatId,
                chatTitle = summary.chatTitle.ifBlank { chatTitle },
                chatType = summary.chatType,
                chatAvatarUrl = summary.chatAvatarUrl ?: chatAvatarUrl,
                callType = summary.callType,
                startVideo = wantVideo,
              )
            } else {
              failCall("امکان شروع تماس وجود ندارد.")
            }
          }
        }
        is ApiResult.Error -> {
          val privacyBlocked =
            res.httpCode == 403 ||
              res.errorCode.equals("CALL_PRIVACY_RESTRICTED", ignoreCase = true)
          failCall(
            if (privacyBlocked) {
              res.message.ifBlank { "به دلیل تنظیمات حریم خصوصی کاربر، امکان برقراری تماس وجود ندارد." }
            } else {
              res.message.ifBlank { "خطا در شروع تماس." }
            }
          )
        }
      }
    }
  }

  fun joinCall(
    callId: Long,
    chatId: Long,
    chatTitle: String,
    chatType: String,
    chatAvatarUrl: String?,
    callType: String,
    startVideo: Boolean = callType == "video",
  ) {
    stopRingtone()
    dismissedIncomingCallId = 0L
    scope.launch {
      myUserId = repo.prefs.getUserId() ?: 0L
      val startMuted = chatType == "channel"
      _state.update {
        ActiveCallUiState(
          phase = CallPhase.CONNECTING,
          callId = callId,
          chatId = chatId,
          chatTitle = chatTitle,
          chatType = chatType,
          chatAvatarUrl = chatAvatarUrl,
          callType = callType,
          isMuted = startMuted,
          isVideoOn = startVideo && !startMuted,
          isSpeakerOn = startVideo || chatType != "private",
          activeChatCalls = it.activeChatCalls,
        )
      }
      when (val res = repo.joinCall(callId, isVideoOn = startVideo && !startMuted, isMuted = startMuted)) {
        is ApiResult.Success -> {
          val detail = res.data.call
          if (detail != null) {
            enterCallWithDetail(detail, wantVideo = startVideo && !startMuted, startMuted = startMuted)
          } else {
            failCall("تماس در دسترس نیست.")
          }
        }
        is ApiResult.Error -> {
          failCall(res.message.ifBlank { "امکان پیوستن به تماس وجود ندارد." })
        }
      }
    }
  }

  fun answerIncomingCall(withVideo: Boolean? = null) {
    val cur = _state.value
    if (!cur.hasIncoming) return
    val useVideo = withVideo ?: (cur.callType == "video")
    joinCall(
      callId = cur.callId,
      chatId = cur.chatId,
      chatTitle = cur.chatTitle,
      chatType = cur.chatType,
      chatAvatarUrl = cur.chatAvatarUrl,
      callType = cur.callType,
      startVideo = useVideo,
    )
  }

  fun declineIncomingCall() {
    val callId = _state.value.callId
    stopRingtone()
    if (callId > 0L) {
      dismissedIncomingCallId = callId
      scope.launch { repo.declineCall(callId) }
    }
    _state.update {
      it.copy(phase = CallPhase.IDLE, callId = 0L, chatId = 0L, errorMessage = null)
    }
  }

  fun leaveCall(endForAll: Boolean = false) {
    val callId = _state.value.callId
    stopRingtone()
    pollJob?.cancel()
    pollJob = null
    timerJob?.cancel()
    timerJob = null
    if (callId > 0L) {
      scope.launch { repo.leaveCall(callId, endForAll = endForAll) }
    }
    cleanupWebRtcAndAudio()
    CardinalCallService.stop(appContext)
    _durationSec.value = 0L
    _state.update {
      ActiveCallUiState(
        phase = CallPhase.IDLE,
        activeChatCalls =
          if (endForAll) it.activeChatCalls.filterValues { c -> c.id != callId }
          else it.activeChatCalls,
      )
    }
  }

  fun clearError() {
    _state.update { it.copy(errorMessage = null, phase = if (it.phase == CallPhase.ENDED) CallPhase.IDLE else it.phase) }
  }

  fun setMinimized(minimized: Boolean) {
    _state.update { it.copy(isMinimized = minimized) }
  }

  fun toggleMute() {
    val cur = _state.value
    if (!cur.canSpeak && cur.isMuted) return
    val nextMuted = !cur.isMuted
    localAudioTrack?.setEnabled(!nextMuted && cur.canSpeak)
    _state.update { it.copy(isMuted = nextMuted) }
    if (cur.callId > 0L) {
      scope.launch {
        repo.updateCallState(cur.callId, UpdateCallStateRequest(isMuted = nextMuted))
      }
    }
  }

  fun toggleVideo() {
    val cur = _state.value
    if (!cur.canSpeak) return
    val hasCamPerm =
      ContextCompat.checkSelfPermission(appContext, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    if (!cur.isVideoOn && !hasCamPerm) {
      _state.update { it.copy(errorMessage = "دسترسی به دوربین داده نشده است.") }
      return
    }
    val nextVideo = !cur.isVideoOn
    _state.update { it.copy(isVideoOn = nextVideo) }
    scope.launch(Dispatchers.Main) {
      if (nextVideo) {
        startLocalVideoCapture()
        updateCallServiceNotification()
        renegotiateAllPeers()
      } else {
        stopLocalVideoCapture()
        peerConnections.values.forEach { pc ->
          val videoTransceiver =
            pc.transceivers.firstOrNull {
              it.mediaType == org.webrtc.MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO
            }
          if (videoTransceiver != null) {
            runCatching {
              videoTransceiver.direction = RtpTransceiver.RtpTransceiverDirection.RECV_ONLY
              videoTransceiver.sender.setTrack(null, false)
            }
          }
        }
        updateCallServiceNotification()
        renegotiateAllPeers()
      }
      if (cur.callId > 0L) {
        scope.launch(Dispatchers.IO) {
          repo.updateCallState(cur.callId, UpdateCallStateRequest(isVideoOn = nextVideo))
        }
      }
    }
  }

  fun switchCamera() {
    val capturer = cameraCapturer ?: return
    runCatching {
      capturer.switchCamera(
        object : CameraVideoCapturer.CameraSwitchHandler {
          override fun onCameraSwitchDone(isFront: Boolean) {
            _state.update { it.copy(isFrontCamera = isFront) }
          }
          override fun onCameraSwitchError(errorDescription: String?) {
            Log.w(tag, "switchCamera error: $errorDescription")
          }
        }
      )
    }
  }

  fun toggleSpeaker() {
    val nextSpeaker = !_state.value.isSpeakerOn
    applySpeakerState(nextSpeaker)
    _state.update { it.copy(isSpeakerOn = nextSpeaker) }
  }

  fun toggleHandRaise() {
    val cur = _state.value
    if (cur.callId <= 0L) return
    val nextRaised = !cur.handRaised
    _state.update { it.copy(handRaised = nextRaised) }
    scope.launch {
      repo.updateCallState(cur.callId, UpdateCallStateRequest(handRaised = nextRaised))
    }
  }

  fun setParticipantCanSpeak(targetUserId: Long, allow: Boolean) {
    val cur = _state.value
    if (cur.callId <= 0L || !cur.isAdmin) return
    scope.launch {
      repo.updateCallState(
        cur.callId,
        UpdateCallStateRequest(targetUserId = targetUserId, canSpeak = allow),
      )
    }
  }

  fun kickParticipant(targetUserId: Long) {
    val cur = _state.value
    if (cur.callId <= 0L || !cur.isAdmin || targetUserId <= 0L || targetUserId == myUserId) return
    scope.launch {
      when (val res = repo.kickCallParticipant(cur.callId, targetUserId)) {
        is ApiResult.Success -> {
          closePeer(targetUserId)
          _state.update { s ->
            s.copy(participants = s.participants.filterNot { it.userId == targetUserId })
          }
        }
        is ApiResult.Error -> {
          _state.update { s ->
            s.copy(errorMessage = res.message.ifBlank { "امکان حذف کاربر از تماس وجود ندارد." })
          }
        }
      }
    }
  }

  private fun failCall(message: String) {
    stopRingtone()
    cleanupWebRtcAndAudio()
    CardinalCallService.stop(appContext)
    _durationSec.value = 0L
    _state.update {
      ActiveCallUiState(
        phase = CallPhase.IDLE,
        errorMessage = message,
        activeChatCalls = it.activeChatCalls,
      )
    }
  }

  private suspend fun enterCallWithDetail(
    detail: CallDetailDto,
    wantVideo: Boolean,
    startMuted: Boolean,
  ) {
    latestSignalId = 0L
    val serverIce = mapIceServers(detail.iceServers)
    synchronized(iceServersCache) {
      iceServersCache.clear()
      iceServersCache.addAll(serverIce)
    }
    val effectiveIsAdmin = detail.canManage || detail.isAdmin
    val canSpeak = detail.canSpeak || effectiveIsAdmin || detail.chatType != "channel"
    val effectiveMuted = if (!canSpeak) true else startMuted
    val effectiveVideo = if (!canSpeak) false else wantVideo
    val joinedParticipants = detail.participants.onlyJoined()
    val initialPhase =
      if (detail.chatType == "private") {
        if (detail.status.equals("active", ignoreCase = true) || joinedParticipants.size >= 2) {
          CallPhase.ACTIVE
        } else {
          CallPhase.RINGING_OUTGOING
        }
      } else {
        CallPhase.ACTIVE
      }

    _state.update {
      it.copy(
        phase = initialPhase,
        callId = detail.id,
        chatId = detail.chatId,
        chatTitle = detail.chatTitle.ifBlank { it.chatTitle },
        chatType = detail.chatType,
        chatAvatarUrl = detail.chatAvatarUrl ?: it.chatAvatarUrl,
        callType = detail.callType,
        initiatorId = detail.initiatorId,
        isAdmin = effectiveIsAdmin,
        canSpeak = canSpeak,
        isMuted = effectiveMuted,
        isVideoOn = effectiveVideo,
        participants = joinedParticipants,
        myUserId = myUserId,
        errorMessage = null,
      )
    }

    ensureWebRtcInitialized()
    configureAudioMode(speakerOn = effectiveVideo || detail.chatType != "private")
    createLocalAudioTrack(enabled = canSpeak && !effectiveMuted)
    if (effectiveVideo) {
      // Await local video capture on Main before creating PeerConnections to avoid track race
      withContext(Dispatchers.Main) {
        startLocalVideoCapture()
      }
    }
    updateCallServiceNotification()
    syncPeerConnections(joinedParticipants, detail.chatType, canSpeak)
    startDurationTimer()
    startPollingLoop(detail.id)
  }

  private fun ensureWebRtcInitialized() {
    if (webrtcInitialized && factory != null && eglBaseInstance != null) return
    val initOptions =
      PeerConnectionFactory.InitializationOptions.builder(appContext)
        .setEnableInternalTracer(false)
        .createInitializationOptions()
    PeerConnectionFactory.initialize(initOptions)
    val egl = EglBase.create()
    eglBaseInstance = egl
    val adm =
      JavaAudioDeviceModule.builder(appContext)
        .setUseHardwareAcousticEchoCanceler(true)
        .setUseHardwareNoiseSuppressor(true)
        .createAudioDeviceModule()
    audioDeviceModule = adm
    val encoderFactory = DefaultVideoEncoderFactory(egl.eglBaseContext, true, false)
    val decoderFactory = SafeVideoDecoderFactory(egl.eglBaseContext)
    factory =
      PeerConnectionFactory.builder()
        .setAudioDeviceModule(adm)
        .setVideoEncoderFactory(encoderFactory)
        .setVideoDecoderFactory(decoderFactory)
        .createPeerConnectionFactory()
    webrtcInitialized = true
  }

  private fun mapIceServers(dtos: List<IceServerDto>): List<PeerConnection.IceServer> {
    val mapped =
      dtos.mapNotNull { dto ->
        val urls = dto.urls.filter { it.isNotBlank() }
        if (urls.isEmpty()) null
        else {
          val builder = PeerConnection.IceServer.builder(urls)
          if (!dto.username.isNullOrBlank()) builder.setUsername(dto.username)
          if (!dto.credential.isNullOrBlank()) builder.setPassword(dto.credential)
          builder.createIceServer()
        }
      }
    if (mapped.isNotEmpty()) return mapped
    return listOf(
      PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
      PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
    )
  }

  private fun createLocalAudioTrack(enabled: Boolean) {
    val f = factory ?: return
    val hasMic =
      ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    if (!hasMic) return
    if (audioSource == null) {
      val constraints = MediaConstraints().apply {
        mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
        mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
        mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
      }
      audioSource = f.createAudioSource(constraints)
    }
    if (localAudioTrack == null) {
      localAudioTrack = f.createAudioTrack("ARDAMSa0", audioSource)
    }
    localAudioTrack?.setEnabled(enabled)
  }

  private fun startLocalVideoCapture() {
    val f = factory ?: return
    val egl = eglBaseInstance ?: return
    val hasCam =
      ContextCompat.checkSelfPermission(appContext, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    if (!hasCam) return
    runCatching {
      if (cameraCapturer == null) {
        val enumerator: CameraEnumerator =
          if (Camera2Enumerator.isSupported(appContext)) {
            Camera2Enumerator(appContext)
          } else {
            Camera1Enumerator(true)
          }
        val deviceName =
          enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
            ?: enumerator.deviceNames.firstOrNull()
            ?: return
        val created =
          enumerator.createCapturer(deviceName, null)
            ?: Camera1Enumerator(true).let { fb ->
              val fbName =
                fb.deviceNames.firstOrNull { fb.isFrontFacing(it) }
                  ?: fb.deviceNames.firstOrNull()
                  ?: return
              fb.createCapturer(fbName, null)
            }
            ?: return
        cameraCapturer = created
        surfaceTextureHelper = SurfaceTextureHelper.create("CardinalCallCap", egl.eglBaseContext)
        videoSource = f.createVideoSource(false)
        created.initialize(surfaceTextureHelper, appContext, videoSource?.capturerObserver)
        localVideoTrack = f.createVideoTrack("ARDAMSv0", videoSource)
        _state.update { it.copy(localVideoTrackVersion = it.localVideoTrackVersion + 1) }
      }
      if (!isVideoCapturing) {
        when {
          com.example.CardinalApplication.effectiveUltraLowEnd ->
            cameraCapturer?.startCapture(320, 240, 15)
          com.example.CardinalApplication.effectiveLowRam ->
            cameraCapturer?.startCapture(480, 360, 20)
          else ->
            cameraCapturer?.startCapture(640, 480, 24)
        }
        isVideoCapturing = true
      }
      localVideoTrack?.setEnabled(true)
      // Attach to existing peer connections (upgrade RECV_ONLY video transceiver when present)
      val vTrack = localVideoTrack
      if (vTrack != null) {
        var remoteVideoUpdated = false
        peerConnections.forEach { (peerId, pc) ->
          val videoTransceiver =
            pc.transceivers.firstOrNull {
              it.mediaType == org.webrtc.MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO
            }
          if (videoTransceiver != null) {
            runCatching {
              val receiverTrack = videoTransceiver.receiver.track()
              if (receiverTrack is VideoTrack) {
                receiverTrack.setEnabled(true)
                if (remoteVideoTracks[peerId] !== receiverTrack) {
                  remoteVideoTracks[peerId] = receiverTrack
                  remoteVideoUpdated = true
                }
              }
              if (videoTransceiver.sender.track() !== vTrack) {
                videoTransceiver.sender.setTrack(vTrack, false)
              }
              if (videoTransceiver.direction != RtpTransceiver.RtpTransceiverDirection.SEND_RECV) {
                videoTransceiver.direction = RtpTransceiver.RtpTransceiverDirection.SEND_RECV
              }
            }
          } else {
            val alreadyHasVideo = pc.senders.any { it.track()?.kind() == "video" }
            if (!alreadyHasVideo) {
              pc.addTrack(vTrack, listOf("ARDAMS"))
            }
          }
        }
        if (remoteVideoUpdated) {
          _state.update { it.copy(remoteVideoTracksVersion = it.remoteVideoTracksVersion + 1) }
        }
      }
    }.onFailure { t ->
      Log.w(tag, "startLocalVideoCapture failed: ${t.message}")
    }
  }

  private fun stopLocalVideoCapture() {
    runCatching {
      localVideoTrack?.setEnabled(false)
      if (isVideoCapturing) {
        cameraCapturer?.stopCapture()
        isVideoCapturing = false
      }
    }
  }

  private fun startPollingLoop(callId: Long) {
    pollJob?.cancel()
    pollJob =
      scope.launch {
        while (isActive && _state.value.callId == callId && _state.value.isInCall) {
          when (val res = repo.pollCall(callId, sinceSignalId = latestSignalId)) {
            is ApiResult.Success -> {
              val data = res.data
              val kicked =
                data.isKicked ||
                  data.myState.equals("kicked", ignoreCase = true) ||
                  data.call?.isKicked == true ||
                  data.call?.myState.equals("kicked", ignoreCase = true)
              if (kicked) {
                stopRingtone()
                pollJob = null
                timerJob?.cancel()
                timerJob = null
                cleanupWebRtcAndAudio()
                CardinalCallService.stop(appContext)
                _durationSec.value = 0L
                _state.update {
                  ActiveCallUiState(
                    phase = CallPhase.IDLE,
                    errorMessage = "شما توسط مدیر از این تماس حذف شدید.",
                    activeChatCalls = it.activeChatCalls.filterValues { c -> c.id != callId },
                  )
                }
                break
              }
              if (data.status.equals("ended", ignoreCase = true) ||
                data.status.equals("declined", ignoreCase = true) ||
                data.status.equals("missed", ignoreCase = true)
              ) {
                leaveCall(endForAll = false)
                break
              }
              if (data.iceServers.isNotEmpty()) {
                val mapped = mapIceServers(data.iceServers)
                synchronized(iceServersCache) {
                  iceServersCache.clear()
                  iceServersCache.addAll(mapped)
                }
              }
              if (data.latestSignalId > latestSignalId) {
                latestSignalId = data.latestSignalId
              }
              val detail = data.call
              val joinedParticipants = data.participants.onlyJoined()
              val meParticipant = joinedParticipants.firstOrNull { it.userId == myUserId }
              val prevCanSpeak = _state.value.canSpeak
              val nextCanSpeak =
                meParticipant?.canSpeak ?: detail?.canSpeak ?: _state.value.canSpeak
              val nextIsAdmin =
                if (detail != null) (detail.canManage || detail.isAdmin) else _state.value.isAdmin
              val nextPhase =
                if (_state.value.chatType != "private" ||
                  data.status.equals("active", ignoreCase = true) ||
                  joinedParticipants.size >= 2
                ) {
                  CallPhase.ACTIVE
                } else {
                  _state.value.phase
                }
              _state.update {
                val nextMuted = if (!nextCanSpeak) true else it.isMuted
                if (
                  it.phase == nextPhase &&
                    it.isAdmin == nextIsAdmin &&
                    it.canSpeak == nextCanSpeak &&
                    it.isMuted == nextMuted &&
                    it.participants == joinedParticipants
                ) {
                  it
                } else {
                  it.copy(
                    phase = nextPhase,
                    isAdmin = nextIsAdmin,
                    canSpeak = nextCanSpeak,
                    isMuted = nextMuted,
                    participants = joinedParticipants,
                  )
                }
              }
              if (prevCanSpeak != nextCanSpeak) {
                localAudioTrack?.setEnabled(nextCanSpeak && !_state.value.isMuted)
                if (!nextCanSpeak && _state.value.isVideoOn) {
                  scope.launch(Dispatchers.Main) { stopLocalVideoCapture() }
                  _state.update { it.copy(isVideoOn = false) }
                }
                renegotiateAllPeers()
              }
              syncPeerConnections(joinedParticipants, _state.value.chatType, nextCanSpeak)
              data.signals.forEach { sig ->
                if (sig.id > latestSignalId) latestSignalId = sig.id
                handleIncomingSignal(callId, sig)
              }
            }
            is ApiResult.Error -> {
              if (res.httpCode == 404 || res.httpCode == 410) {
                leaveCall(endForAll = false)
                break
              }
            }
          }
          delay(1200L)
        }
      }
  }

  private fun syncPeerConnections(
    participants: List<CallParticipantDto>,
    chatType: String,
    myCanSpeak: Boolean,
  ) {
    val activePeerIds = participants.map { it.userId }.filter { it != myUserId && it > 0L }.toSet()
    // Remove departed peers
    peerConnections.keys.toList().forEach { peerId ->
      if (peerId !in activePeerIds) {
        closePeer(peerId)
      }
    }
    // Create missing peer connections
    participants.forEach { peer ->
      if (peer.userId <= 0L || peer.userId == myUserId) return@forEach
      // Channel optimization: two listen-only peers do not connect to each other
      if (chatType == "channel" && !myCanSpeak && !peer.canSpeak) return@forEach
      if (!peerConnections.containsKey(peer.userId)) {
        val pc = createPeerConnection(peer.userId, chatType == "channel" && !myCanSpeak)
        if (pc != null && myUserId > 0L && myUserId < peer.userId) {
          createAndSendOffer(peer.userId, pc)
        }
      }
    }
    updateConnectedPeerCount()
  }

  private fun createPeerConnection(peerId: Long, receiveOnly: Boolean): PeerConnection? {
    val f = factory ?: return null
    val servers = synchronized(iceServersCache) { iceServersCache.toList() }
    val rtcConfig =
      PeerConnection.RTCConfiguration(servers).apply {
        sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
      }
    val observer =
      object : PeerConnection.Observer {
        override fun onSignalingChange(newState: PeerConnection.SignalingState?) {
          if (newState == PeerConnection.SignalingState.STABLE &&
            pendingRenegotiate.remove(peerId) == true
          ) {
            peerConnections[peerId]?.let { stablePc ->
              createAndSendOffer(peerId, stablePc)
            }
          }
        }
        override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
          updateConnectedPeerCount()
          when (newState) {
            PeerConnection.IceConnectionState.CONNECTED,
            PeerConnection.IceConnectionState.COMPLETED -> {
              iceRestartAttempts[peerId] = 0
              iceRestartJobs.remove(peerId)?.cancel()
            }
            PeerConnection.IceConnectionState.FAILED,
            PeerConnection.IceConnectionState.DISCONNECTED -> {
              if (myUserId > 0L && myUserId < peerId) {
                scheduleIceRestart(peerId)
              }
            }
            else -> Unit
          }
        }
        override fun onIceConnectionReceivingChange(receiving: Boolean) {}
        override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) {}
        override fun onIceCandidate(candidate: IceCandidate?) {
          val cand = candidate ?: return
          val callId = _state.value.callId
          if (callId <= 0L) return
          val json =
            JSONObject()
              .put("sdpMid", cand.sdpMid ?: "")
              .put("sdpMLineIndex", cand.sdpMLineIndex)
              .put("candidate", cand.sdp)
              .toString()
          scope.launch {
            repo.sendCallSignal(callId, peerId, "ice", json)
          }
        }
        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
        override fun onAddStream(stream: MediaStream?) {
          stream?.audioTracks?.forEach { at -> runCatching { at.setEnabled(true) } }
          val vt = stream?.videoTracks?.firstOrNull()
          if (vt != null) {
            registerRemoteVideoTrack(peerId, vt)
          }
        }
        override fun onRemoveStream(stream: MediaStream?) {
          val cur = remoteVideoTracks[peerId] ?: return
          val containsCurrent = stream?.videoTracks?.any { it === cur } == true
          if (containsCurrent) {
            remoteVideoTracks.remove(peerId)
            _state.update { it.copy(remoteVideoTracksVersion = it.remoteVideoTracksVersion + 1) }
          }
        }
        override fun onDataChannel(dc: DataChannel?) {}
        override fun onRenegotiationNeeded() {}
        override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
          val track = receiver?.track()
          if (track is AudioTrack) {
            runCatching { track.setEnabled(true) }
          } else if (track is VideoTrack) {
            registerRemoteVideoTrack(peerId, track)
          }
        }
        override fun onTrack(transceiver: RtpTransceiver?) {
          val track = transceiver?.receiver?.track()
          if (track is AudioTrack) {
            runCatching { track.setEnabled(true) }
          } else if (track is VideoTrack) {
            registerRemoteVideoTrack(peerId, track)
          }
        }
      }
    val pc = f.createPeerConnection(rtcConfig, observer) ?: return null
    val isInitialOfferer = myUserId > 0L && myUserId < peerId
    if (isInitialOfferer) {
      if (receiveOnly) {
        pc.addTransceiver(
          org.webrtc.MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO,
          RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY),
        )
        pc.addTransceiver(
          org.webrtc.MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,
          RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY),
        )
      } else {
        localAudioTrack?.let { pc.addTrack(it, listOf("ARDAMS")) }
        val vTrack = localVideoTrack
        if (_state.value.isVideoOn && vTrack != null) {
          pc.addTrack(vTrack, listOf("ARDAMS"))
        } else {
          // Reserve a RECV_ONLY video transceiver so mid-call camera toggle avoids m-line mismatch.
          pc.addTransceiver(
            org.webrtc.MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,
            RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY),
          )
        }
      }
    }
    peerConnections[peerId] = pc
    return pc
  }

  private fun preferVp8InSdp(sdp: String): String {
    if (sdp.isBlank()) return sdp
    val lineSep = if (sdp.contains("\r\n")) "\r\n" else "\n"
    val lines = sdp.split(lineSep).toMutableList()
    val videoMLineIdx = lines.indexOfFirst { it.startsWith("m=video ") }
    if (videoMLineIdx < 0) return sdp

    var sectionEnd = lines.size
    for (i in (videoMLineIdx + 1) until lines.size) {
      if (lines[i].startsWith("m=")) {
        sectionEnd = i
        break
      }
    }

    val vp8PayloadTypes = LinkedHashSet<String>()
    val rtxToApt = LinkedHashMap<String, String>()
    for (i in (videoMLineIdx + 1) until sectionEnd) {
      val line = lines[i]
      if (line.startsWith("a=rtpmap:")) {
        val parts = line.removePrefix("a=rtpmap:").split(" ", limit = 2)
        if (parts.size == 2 && parts[1].startsWith("VP8/", ignoreCase = true)) {
          vp8PayloadTypes.add(parts[0].trim())
        }
      } else if (line.startsWith("a=fmtp:")) {
        val parts = line.removePrefix("a=fmtp:").split(" ", limit = 2)
        if (parts.size == 2) {
          val rtxPt = parts[0].trim()
          val aptMatch = sdpAptRegex.find(parts[1])
          if (aptMatch != null) {
            rtxToApt[rtxPt] = aptMatch.groupValues[1]
          }
        }
      }
    }
    if (vp8PayloadTypes.isEmpty()) return sdp

    val mParts = lines[videoMLineIdx].split(" ")
    if (mParts.size <= 3) return sdp
    val header = mParts.take(3)
    val payloads = mParts.drop(3)

    val prioritized = ArrayList<String>(payloads.size)
    val remaining = ArrayList<String>(payloads.size)
    for (pt in payloads) {
      val apt = rtxToApt[pt]
      if (pt in vp8PayloadTypes || (apt != null && apt in vp8PayloadTypes)) {
        prioritized.add(pt)
      } else {
        remaining.add(pt)
      }
    }
    if (prioritized.isEmpty()) return sdp
    lines[videoMLineIdx] = (header + prioritized + remaining).joinToString(" ")
    return lines.joinToString(lineSep)
  }

  private fun bindLocalTracksToMatchedTransceivers(
    peerId: Long,
    pc: PeerConnection,
    receiveOnly: Boolean,
  ) {
    val transceivers = runCatching { pc.transceivers }.getOrDefault(emptyList())
    var videoTrackUpdated = false
    for (tr in transceivers) {
      val receiverTrack = runCatching { tr.receiver.track() }.getOrNull()
      if (receiverTrack is VideoTrack) {
        runCatching { receiverTrack.setEnabled(true) }
        if (remoteVideoTracks[peerId] !== receiverTrack) {
          remoteVideoTracks[peerId] = receiverTrack
          videoTrackUpdated = true
        }
      }
      val mediaType = runCatching { tr.mediaType }.getOrNull() ?: continue
      if (mediaType == org.webrtc.MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO) {
        if (receiveOnly) {
          if (tr.direction != RtpTransceiver.RtpTransceiverDirection.RECV_ONLY) {
            runCatching { tr.direction = RtpTransceiver.RtpTransceiverDirection.RECV_ONLY }
          }
        } else {
          val aTrack = localAudioTrack
          if (aTrack != null) {
            if (tr.sender.track() !== aTrack) {
              runCatching { tr.sender.setTrack(aTrack, false) }
            }
            if (tr.direction != RtpTransceiver.RtpTransceiverDirection.SEND_RECV) {
              runCatching { tr.direction = RtpTransceiver.RtpTransceiverDirection.SEND_RECV }
            }
          }
        }
      } else if (mediaType == org.webrtc.MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO) {
        val vTrack = localVideoTrack
        if (!receiveOnly && _state.value.isVideoOn && vTrack != null) {
          if (tr.sender.track() !== vTrack) {
            runCatching { tr.sender.setTrack(vTrack, false) }
          }
          if (tr.direction != RtpTransceiver.RtpTransceiverDirection.SEND_RECV) {
            runCatching { tr.direction = RtpTransceiver.RtpTransceiverDirection.SEND_RECV }
          }
        } else {
          if (tr.direction != RtpTransceiver.RtpTransceiverDirection.RECV_ONLY) {
            runCatching { tr.direction = RtpTransceiver.RtpTransceiverDirection.RECV_ONLY }
          }
        }
      }
    }
    if (videoTrackUpdated) {
      _state.update { it.copy(remoteVideoTracksVersion = it.remoteVideoTracksVersion + 1) }
    }
  }

  private fun registerRemoteVideoTrack(peerId: Long, track: VideoTrack) {
    runCatching { track.setEnabled(true) }
    val prev = remoteVideoTracks[peerId]
    if (prev !== track) {
      remoteVideoTracks[peerId] = track
      _state.update { it.copy(remoteVideoTracksVersion = it.remoteVideoTracksVersion + 1) }
    }
  }

  private class SafeVideoDecoderFactory(eglContext: EglBase.Context) : VideoDecoderFactory {
    private val hwFactory = DefaultVideoDecoderFactory(eglContext)
    private val swFactory = SoftwareVideoDecoderFactory()

    override fun createDecoder(codecInfo: VideoCodecInfo): VideoDecoder? {
      if (codecInfo.name.equals("H264", ignoreCase = true) && isH264HighProfile(codecInfo)) {
        return runCatching { swFactory.createDecoder(codecInfo) }.getOrNull()
      }
      val hw = runCatching { hwFactory.createDecoder(codecInfo) }.getOrNull()
      val sw = runCatching { swFactory.createDecoder(codecInfo) }.getOrNull()
      if (
        hw != null &&
          sw != null &&
          (codecInfo.name.equals("VP8", ignoreCase = true) ||
            codecInfo.name.equals("H264", ignoreCase = true))
      ) {
        return VideoDecoderFallback(sw, hw)
      }
      return hw ?: sw
    }

    override fun getSupportedCodecs(): Array<VideoCodecInfo> {
      val hwCodecs = runCatching { hwFactory.supportedCodecs }.getOrDefault(emptyArray())
      val swCodecs = runCatching { swFactory.supportedCodecs }.getOrDefault(emptyArray())
      val combined = ArrayList<VideoCodecInfo>(hwCodecs.size + swCodecs.size)
      val seen = HashSet<String>()
      fun addFiltered(codec: VideoCodecInfo) {
        if (codec.name.equals("H264", ignoreCase = true) && isH264HighProfile(codec)) return
        val key = "${codec.name.uppercase()}:${codec.params["profile-level-id"] ?: ""}"
        if (seen.add(key)) combined.add(codec)
      }
      hwCodecs.filter { it.name.equals("VP8", ignoreCase = true) }.forEach(::addFiltered)
      swCodecs.filter { it.name.equals("VP8", ignoreCase = true) }.forEach(::addFiltered)
      hwCodecs.filter { it.name.equals("H264", ignoreCase = true) }.forEach(::addFiltered)
      swCodecs.filter { it.name.equals("H264", ignoreCase = true) }.forEach(::addFiltered)
      hwCodecs.forEach(::addFiltered)
      swCodecs.forEach(::addFiltered)
      return combined.toTypedArray()
    }

    private fun isH264HighProfile(codec: VideoCodecInfo): Boolean {
      val profileLevelId = codec.params["profile-level-id"]?.lowercase() ?: return false
      return profileLevelId.startsWith("6400") || profileLevelId.startsWith("640c")
    }
  }

  private fun scheduleIceRestart(peerId: Long) {
    if (iceRestartJobs[peerId]?.isActive == true) return
    val attempts = iceRestartAttempts[peerId] ?: 0
    if (attempts >= 2) return
    iceRestartJobs[peerId] =
      scope.launch {
        delay(1000L)
        val pc = peerConnections[peerId] ?: return@launch
        val curIce = pc.iceConnectionState()
        if (!_state.value.isInCall) return@launch
        if (curIce == PeerConnection.IceConnectionState.FAILED ||
          curIce == PeerConnection.IceConnectionState.DISCONNECTED
        ) {
          val nextAttempt = (iceRestartAttempts[peerId] ?: 0) + 1
          if (nextAttempt <= 2) {
            iceRestartAttempts[peerId] = nextAttempt
            Log.d(tag, "Auto ICE restart attempt $nextAttempt for peer $peerId")
            createAndSendOffer(peerId, pc, iceRestart = true)
          }
        }
      }
  }

  private fun createAndSendOffer(
    peerId: Long,
    pc: PeerConnection,
    iceRestart: Boolean = false,
  ) {
    val callId = _state.value.callId
    if (callId <= 0L) return
    if (makingOffer[peerId] == true || pc.signalingState() != PeerConnection.SignalingState.STABLE) {
      pendingRenegotiate[peerId] = true
      return
    }
    val constraints =
      MediaConstraints().apply {
        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
        if (iceRestart) {
          mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
        }
      }
    makingOffer[peerId] = true
    pc.createOffer(
      object : SimpleSdpObserver() {
        override fun onCreateSuccess(desc: SessionDescription?) {
          val offer = desc ?: run {
            makingOffer[peerId] = false
            return
          }
          val preferredOffer = SessionDescription(offer.type, preferVp8InSdp(offer.description))
          pc.setLocalDescription(
            object : SimpleSdpObserver() {
              override fun onSetSuccess() {
                makingOffer[peerId] = false
                val payload =
                  JSONObject()
                    .put("type", "offer")
                    .put("sdp", preferredOffer.description)
                    .toString()
                scope.launch { repo.sendCallSignal(callId, peerId, "offer", payload) }
              }
              override fun onSetFailure(error: String?) {
                makingOffer[peerId] = false
                super.onSetFailure(error)
              }
            },
            preferredOffer,
          )
        }
        override fun onCreateFailure(error: String?) {
          makingOffer[peerId] = false
          super.onCreateFailure(error)
        }
      },
      constraints,
    )
  }

  private fun renegotiateAllPeers() {
    peerConnections.forEach { (peerId, pc) ->
      createAndSendOffer(peerId, pc)
    }
  }

  private fun handleIncomingSignal(callId: Long, signal: CallSignalDto) {
    val peerId = signal.fromUserId
    if (peerId <= 0L || peerId == myUserId) return
    val pc =
      peerConnections[peerId]
        ?: createPeerConnection(
          peerId,
          _state.value.chatType == "channel" && !_state.value.canSpeak,
        )
        ?: return
    when (signal.type.lowercase()) {
      "offer", "renegotiate" -> {
        val sdp = extractSdp(signal.payload) ?: return
        val isPolite = myUserId > peerId
        val offerCollision =
          makingOffer[peerId] == true || pc.signalingState() != PeerConnection.SignalingState.STABLE
        val shouldIgnore = !isPolite && offerCollision
        ignoreOffer[peerId] = shouldIgnore
        if (shouldIgnore) {
          Log.d(tag, "Ignoring glare offer from peer $peerId (impolite)")
          return
        }
        val remoteDesc = SessionDescription(SessionDescription.Type.OFFER, sdp)
        val applyOffer = {
          pc.setRemoteDescription(
            object : SimpleSdpObserver() {
              override fun onSetSuccess() {
                drainPendingIce(peerId, pc)
                val receiveOnly = _state.value.chatType == "channel" && !_state.value.canSpeak
                bindLocalTracksToMatchedTransceivers(peerId, pc, receiveOnly)
                val constraints =
                  MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
                  }
                pc.createAnswer(
                  object : SimpleSdpObserver() {
                    override fun onCreateSuccess(desc: SessionDescription?) {
                      val answer = desc ?: return
                      val preferredAnswer =
                        SessionDescription(answer.type, preferVp8InSdp(answer.description))
                      pc.setLocalDescription(
                        object : SimpleSdpObserver() {
                          override fun onSetSuccess() {
                            val payload =
                              JSONObject()
                                .put("type", "answer")
                                .put("sdp", preferredAnswer.description)
                                .toString()
                            scope.launch { repo.sendCallSignal(callId, peerId, "answer", payload) }
                          }
                        },
                        preferredAnswer,
                      )
                    }
                  },
                  constraints,
                )
              }
            },
            remoteDesc,
          )
        }
        if (offerCollision && isPolite && pc.signalingState() == PeerConnection.SignalingState.HAVE_LOCAL_OFFER) {
          pc.setLocalDescription(
            object : SimpleSdpObserver() {
              override fun onSetSuccess() {
                applyOffer()
              }
              override fun onSetFailure(error: String?) {
                super.onSetFailure(error)
                applyOffer()
              }
            },
            SessionDescription(SessionDescription.Type.ROLLBACK, ""),
          )
        } else {
          applyOffer()
        }
      }
      "answer" -> {
        if (pc.signalingState() != PeerConnection.SignalingState.HAVE_LOCAL_OFFER) {
          Log.d(tag, "Skipping answer for peer $peerId in state ${pc.signalingState()}")
          return
        }
        val sdp = extractSdp(signal.payload) ?: return
        val remoteDesc = SessionDescription(SessionDescription.Type.ANSWER, sdp)
        pc.setRemoteDescription(
          object : SimpleSdpObserver() {
            override fun onSetSuccess() {
              drainPendingIce(peerId, pc)
              var remoteVideoUpdated = false
              runCatching { pc.transceivers }.getOrDefault(emptyList()).forEach { tr ->
                val receiverTrack = runCatching { tr.receiver.track() }.getOrNull()
                if (receiverTrack is VideoTrack) {
                  runCatching { receiverTrack.setEnabled(true) }
                  if (remoteVideoTracks[peerId] !== receiverTrack) {
                    remoteVideoTracks[peerId] = receiverTrack
                    remoteVideoUpdated = true
                  }
                }
              }
              if (remoteVideoUpdated) {
                _state.update { it.copy(remoteVideoTracksVersion = it.remoteVideoTracksVersion + 1) }
              }
            }
          },
          remoteDesc,
        )
      }
      "ice", "ice_candidate" -> {
        val json = runCatching { JSONObject(signal.payload) }.getOrNull() ?: return
        val candidate =
          IceCandidate(
            json.optString("sdpMid", ""),
            json.optInt("sdpMLineIndex", 0),
            json.optString("candidate", ""),
          )
        if (candidate.sdp.isBlank()) return
        if (ignoreOffer[peerId] == true) return
        if (pc.remoteDescription != null) {
          pc.addIceCandidate(candidate)
        } else {
          pendingIceCandidates.getOrPut(peerId) { mutableListOf() }.add(candidate)
        }
      }
    }
  }

  private fun extractSdp(payload: String): String? {
    val trimmed = payload.trim()
    if (trimmed.startsWith("{")) {
      return runCatching { JSONObject(trimmed).optString("sdp", "") }.getOrNull()?.ifBlank { null }
    }
    return trimmed.ifBlank { null }
  }

  private fun drainPendingIce(peerId: Long, pc: PeerConnection) {
    val list = pendingIceCandidates.remove(peerId) ?: return
    list.forEach { pc.addIceCandidate(it) }
  }

  private fun closePeer(peerId: Long) {
    iceRestartJobs.remove(peerId)?.cancel()
    iceRestartAttempts.remove(peerId)
    makingOffer.remove(peerId)
    pendingRenegotiate.remove(peerId)
    ignoreOffer.remove(peerId)
    pendingIceCandidates.remove(peerId)
    remoteVideoTracks.remove(peerId)
    peerConnections.remove(peerId)?.let { pc ->
      runCatching { pc.close() }
      runCatching { pc.dispose() }
    }
    _state.update { it.copy(remoteVideoTracksVersion = it.remoteVideoTracksVersion + 1) }
  }

  private fun updateConnectedPeerCount() {
    val count =
      peerConnections.values.count { pc ->
        val s = pc.iceConnectionState()
        s == PeerConnection.IceConnectionState.CONNECTED ||
          s == PeerConnection.IceConnectionState.COMPLETED
      }
    _state.update {
      if (it.connectedPeerCount == count) it else it.copy(connectedPeerCount = count)
    }
  }

  private fun startDurationTimer() {
    timerJob?.cancel()
    _durationSec.value = 0L
    timerJob =
      scope.launch {
        while (isActive && _state.value.isInCall) {
          delay(1000L)
          if (_state.value.phase == CallPhase.ACTIVE) {
            _durationSec.value += 1L
          }
        }
      }
  }

  private fun updateCallServiceNotification() {
    val cur = _state.value
    if (!cur.isInCall) return
    val subtitle =
      when {
        cur.chatType == "channel" -> "لایو کانال • ${cur.participants.size} نفر"
        cur.chatType == "group" -> "تماس گروهی • ${cur.participants.size} نفر"
        cur.isVideoOn -> "تماس تصویری در حال انجام"
        else -> "تماس صوتی در حال انجام"
      }
    CardinalCallService.startOrUpdate(
      appContext,
      title = cur.chatTitle.ifBlank { "تماس کاردینال" },
      subtitle = subtitle,
      isVideoOn = cur.isVideoOn,
    )
  }

  @Suppress("DEPRECATION")
  private fun configureAudioMode(speakerOn: Boolean) {
    val am = audioManager ?: return
    runCatching {
      if (!hasSavedAudioState) {
        prevAudioMode = am.mode
        prevSpeakerphoneOn = am.isSpeakerphoneOn
        prevMicrophoneMute = am.isMicrophoneMute
        hasSavedAudioState = true
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val attrs =
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        audioFocusRequest =
          AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attrs)
            .build()
        audioFocusRequest?.let { am.requestAudioFocus(it) }
      } else {
        am.requestAudioFocus(
          null,
          AudioManager.STREAM_VOICE_CALL,
          AudioManager.AUDIOFOCUS_GAIN_TRANSIENT,
        )
      }
      am.mode = AudioManager.MODE_IN_COMMUNICATION
      am.isMicrophoneMute = false
      applySpeakerState(speakerOn)
    }
  }

  @Suppress("DEPRECATION")
  private fun applySpeakerState(speakerOn: Boolean) {
    val am = audioManager ?: return
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val devices = am.availableCommunicationDevices
        val target =
          if (speakerOn) {
            devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
          } else {
            devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
              ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET }
              ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES }
              ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_HEADSET }
              ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
          }
        if (target != null) {
          am.setCommunicationDevice(target)
          return@runCatching
        }
      }
      am.isSpeakerphoneOn = speakerOn
    }
  }

  @Suppress("DEPRECATION")
  private fun releaseAudioMode() {
    val am = audioManager ?: return
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        am.clearCommunicationDevice()
      }
      if (hasSavedAudioState) {
        am.isSpeakerphoneOn = prevSpeakerphoneOn
        am.isMicrophoneMute = prevMicrophoneMute
        am.mode = prevAudioMode
        hasSavedAudioState = false
      } else {
        am.isSpeakerphoneOn = false
        am.mode = AudioManager.MODE_NORMAL
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
        audioFocusRequest = null
      } else {
        am.abandonAudioFocus(null)
      }
    }
  }

  private fun startRingtone() {
    runCatching {
      if (ringtone?.isPlaying == true) return
      val uri =
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
          ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
      ringtone = RingtoneManager.getRingtone(appContext, uri)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        ringtone?.isLooping = true
      }
      ringtone?.play()
    }
  }

  private fun stopRingtone() {
    val active = ringtone
    ringtone = null
    if (active != null) {
      runCatching { active.stop() }
    }
  }

  private fun cleanupWebRtcAndAudio() {
    iceRestartJobs.values.forEach { it.cancel() }
    iceRestartJobs.clear()
    iceRestartAttempts.clear()
    makingOffer.clear()
    pendingRenegotiate.clear()
    ignoreOffer.clear()
    pendingIceCandidates.clear()
    remoteVideoTracks.clear()
    peerConnections.keys.toList().forEach { id ->
      peerConnections.remove(id)?.let { pc ->
        runCatching { pc.close() }
        runCatching { pc.dispose() }
      }
    }
    runCatching { cameraCapturer?.stopCapture() }
    isVideoCapturing = false
    runCatching { cameraCapturer?.dispose() }
    cameraCapturer = null
    runCatching { localVideoTrack?.dispose() }
    localVideoTrack = null
    runCatching { videoSource?.dispose() }
    videoSource = null
    runCatching { surfaceTextureHelper?.dispose() }
    surfaceTextureHelper = null
    runCatching { localAudioTrack?.dispose() }
    localAudioTrack = null
    runCatching { audioSource?.dispose() }
    audioSource = null
    releaseAudioMode()
  }

  private open class SimpleSdpObserver : SdpObserver {
    override fun onCreateSuccess(desc: SessionDescription?) {}
    override fun onSetSuccess() {}
    override fun onCreateFailure(error: String?) {
      Log.w("CardinalCallManager", "SDP create error: $error")
    }
    override fun onSetFailure(error: String?) {
      Log.w("CardinalCallManager", "SDP set error: $error")
    }
  }
}
