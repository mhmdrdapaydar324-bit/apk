package com.example.ui.components

import android.graphics.Outline
import android.view.View
import android.view.ViewOutlineProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.call.ActiveCallUiState
import com.example.call.CallPhase
import com.example.data.model.CallParticipantDto
import com.example.data.model.CallSummaryDto
import kotlinx.coroutines.flow.StateFlow
import android.os.SystemClock
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoFrame
import org.webrtc.VideoSink
import org.webrtc.VideoTrack

private val CallGreen = Color(0xFF10B981)
private val CallRed = Color(0xFFEF4444)
private val CallDarkTop = Color(0xFF0F172A)
private val CallDarkBottom = Color(0xFF1E293B)

fun formatCallDuration(seconds: Long): String {
  val s = seconds.coerceAtLeast(0L)
  val h = s / 3600L
  val m = (s % 3600L) / 60L
  val sec = s % 60L
  return if (h > 0L) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

@Composable
fun LiveChatCallBanner(
  call: CallSummaryDto,
  onJoinClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = CallGreen.copy(alpha = 0.14f),
    modifier =
      modifier
        .fillMaxWidth()
        .clickable(onClick = onJoinClick)
        .testTag("live_chat_call_banner"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.weight(1f),
      ) {
        Box(
          modifier = Modifier.size(10.dp).clip(CircleShape).background(CallGreen),
        )
        Column {
          Text(
            text =
              if (call.chatType == "channel") "پخش زنده کانال در حال اجرا"
              else if (call.callType == "video") "تماس تصویری فعال"
              else "چت صوتی فعال",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = CallGreen,
          )
          Text(
            text = "${call.participantCount.coerceAtLeast(1)} نفر در تماس",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Button(
        onClick = onJoinClick,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = CallGreen, contentColor = Color.White),
        modifier = Modifier.height(36.dp).testTag("live_chat_call_join_btn"),
      ) {
        Text("پیوستن", fontWeight = FontWeight.Bold, fontSize = 12.sp)
      }
    }
  }
}

@Composable
fun MiniCallBar(
  callState: ActiveCallUiState,
  onExpand: () -> Unit,
  onToggleMute: () -> Unit,
  onHangup: () -> Unit,
  durationSecFlow: StateFlow<Long>? = null,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = CallGreen,
    contentColor = Color.White,
    shadowElevation = 6.dp,
    shape = RoundedCornerShape(14.dp),
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 6.dp)
        .clickable(onClick = onExpand)
        .testTag("mini_call_bar"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.weight(1f),
      ) {
        Icon(Icons.Default.PhoneInTalk, contentDescription = null, modifier = Modifier.size(20.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = callState.chatTitle.ifBlank { "تماس فعال" },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
          )
          MiniCallTimerText(
            phase = callState.phase,
            fallbackDurationSec = callState.durationSec,
            durationSecFlow = durationSecFlow,
          )
        }
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onToggleMute, modifier = Modifier.size(48.dp)) {
          Icon(
            imageVector = if (callState.isMuted) Icons.Default.MicOff else Icons.Default.Mic,
            contentDescription = if (callState.isMuted) "وصل صدا" else "قطع صدا",
            tint = Color.White,
          )
        }
        IconButton(onClick = onHangup, modifier = Modifier.size(48.dp)) {
          Icon(
            imageVector = Icons.Default.CallEnd,
            contentDescription = "پایان تماس",
            tint = Color.White,
          )
        }
      }
    }
  }
}

@Composable
fun IncomingCallOverlay(
  callState: ActiveCallUiState,
  onAcceptAudio: () -> Unit,
  onAcceptVideo: () -> Unit,
  onDecline: () -> Unit,
) {
  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(Brush.verticalGradient(listOf(CallDarkTop, CallDarkBottom)))
        .statusBarsPadding()
        .navigationBarsPadding()
        .testTag("incoming_call_overlay"),
    contentAlignment = Alignment.Center,
  ) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .heightIn(min = maxHeight)
          .padding(vertical = 28.dp, horizontal = 24.dp),
      ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
          text = if (callState.callType == "video") "تماس تصویری ورودی" else "تماس صوتی ورودی",
          color = CallGreen,
          fontWeight = FontWeight.SemiBold,
          fontSize = 15.sp,
        )
        Spacer(Modifier.height(28.dp))
        CardinalAvatar(
          title = callState.chatTitle.ifBlank { callState.initiatorName },
          avatarUrl = callState.chatAvatarUrl,
          avatarColor = null,
          size = 112.dp,
        )
        Spacer(Modifier.height(20.dp))
        Text(
          text = callState.chatTitle.ifBlank { callState.initiatorName },
          color = Color.White,
          fontSize = 24.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        Text(
          text = "تماس رمزگذاری‌شده همتا‌به‌همتا",
          color = Color.White.copy(alpha = 0.7f),
          fontSize = 13.sp,
        )
      }

      Row(
        horizontalArrangement = Arrangement.spacedBy(28.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        CallRoundActionButton(
          icon = Icons.Default.CallEnd,
          label = "رد",
          bgColor = CallRed,
          onClick = onDecline,
          testTag = "incoming_call_decline_btn",
        )
        if (callState.callType == "video") {
          CallRoundActionButton(
            icon = Icons.Default.Call,
            label = "صوتی",
            bgColor = Color(0xFF334155),
            onClick = onAcceptAudio,
            testTag = "incoming_call_accept_audio_btn",
          )
          CallRoundActionButton(
            icon = Icons.Default.Videocam,
            label = "تصویری",
            bgColor = CallGreen,
            onClick = onAcceptVideo,
            testTag = "incoming_call_accept_video_btn",
          )
        } else {
          CallRoundActionButton(
            icon = Icons.Default.Call,
            label = "پاسخ",
            bgColor = CallGreen,
            onClick = onAcceptAudio,
            testTag = "incoming_call_accept_btn",
          )
        }
      }
    }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActiveCallScreen(
  callState: ActiveCallUiState,
  eglBaseContext: EglBase.Context?,
  localVideoTrack: VideoTrack?,
  getRemoteVideoTrack: (Long) -> VideoTrack?,
  firstRemoteVideoTrack: VideoTrack?,
  onMinimize: () -> Unit,
  onToggleMute: () -> Unit,
  onToggleVideo: () -> Unit,
  onSwitchCamera: () -> Unit,
  onToggleSpeaker: () -> Unit,
  onToggleHandRaise: () -> Unit,
  onAllowSpeak: (Long, Boolean) -> Unit,
  onKickParticipant: (Long) -> Unit = {},
  onHangup: (Boolean) -> Unit,
  durationSecFlow: StateFlow<Long>? = null,
) {
  val view = LocalView.current
  DisposableEffect(view) {
    val prevKeep = view.keepScreenOn
    view.keepScreenOn = true
    onDispose { view.keepScreenOn = prevKeep }
  }
  var showParticipantsSheet by remember { mutableStateOf(false) }
  var kickConfirmTarget by remember { mutableStateOf<CallParticipantDto?>(null) }
  var remoteVideoFill by remember { mutableStateOf(false) }
  val hasFullScreenRemoteVideo =
    !callState.isGroupOrChannel && firstRemoteVideoTrack != null && eglBaseContext != null

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .then(
          if (hasFullScreenRemoteVideo) {
            Modifier.background(Color.Black)
          } else {
            Modifier.background(Brush.verticalGradient(listOf(CallDarkTop, CallDarkBottom)))
          }
        )
        .statusBarsPadding()
        .navigationBarsPadding()
        .testTag("active_call_screen"),
  ) {
    // Isolated video stage: does NOT read durationSec so 1-second timer ticks never recompose video surfaces.
    CallVideoStage(
      isGroupOrChannel = callState.isGroupOrChannel,
      firstRemoteVideoTrack = firstRemoteVideoTrack,
      localVideoTrack = localVideoTrack,
      eglBaseContext = eglBaseContext,
      participants = callState.participants,
      isVideoOn = callState.isVideoOn,
      isFrontCamera = callState.isFrontCamera,
      remoteVideoFill = remoteVideoFill,
      onToggleRemoteVideoFill = { remoteVideoFill = !remoteVideoFill },
      getRemoteVideoTrack = getRemoteVideoTrack,
    )

    if (!callState.isGroupOrChannel && (firstRemoteVideoTrack == null || eglBaseContext == null)) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxSize().padding(bottom = 80.dp),
      ) {
        CardinalAvatar(
          title = callState.chatTitle.ifBlank { "کاربر" },
          avatarUrl = callState.chatAvatarUrl,
          avatarColor = null,
          size = 120.dp,
        )
        Spacer(Modifier.height(20.dp))
        Text(
          text = callState.chatTitle.ifBlank { "تماس کاردینال" },
          color = Color.White,
          fontSize = 24.sp,
          fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(6.dp))
        AudioCallStatusLabel(
          phase = callState.phase,
          fallbackDurationSec = callState.durationSec,
          durationSecFlow = durationSecFlow,
        )
      }
    }

    // Top bar
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      IconButton(
        onClick = onMinimize,
        modifier = Modifier.size(48.dp).testTag("call_minimize_btn"),
      ) {
        Icon(
          Icons.Default.KeyboardArrowDown,
          contentDescription = "کوچک کردن تماس",
          tint = Color.White,
          modifier = Modifier.size(28.dp),
        )
      }
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
          text = callState.chatTitle.ifBlank { "تماس" },
          color = Color.White,
          fontWeight = FontWeight.Bold,
          fontSize = 15.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        CallTimerLabel(
          phase = callState.phase,
          fallbackDurationSec = callState.durationSec,
          durationSecFlow = durationSecFlow,
        )
      }
      if (callState.isGroupOrChannel) {
        IconButton(
          onClick = { showParticipantsSheet = true },
          modifier = Modifier.size(48.dp).testTag("call_participants_btn"),
        ) {
          Icon(
            Icons.Default.People,
            contentDescription = "شرکت‌کنندگان",
            tint = Color.White,
          )
        }
      } else {
        Spacer(Modifier.size(48.dp))
      }
    }

    // Bottom controls bar
    Column(
      modifier =
        Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .background(Color.Black.copy(alpha = 0.45f))
          .padding(horizontal = 16.dp, vertical = 18.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (callState.chatType == "channel" && !callState.canSpeak) {
          CallRoundActionButton(
            icon = Icons.Default.PanTool,
            label = if (callState.handRaised) "دست پایین" else "اجازه صحبت",
            bgColor = if (callState.handRaised) Color(0xFFD97706) else Color(0xFF334155),
            onClick = onToggleHandRaise,
            testTag = "call_hand_raise_btn",
          )
        } else {
          CallRoundActionButton(
            icon = if (callState.isMuted) Icons.Default.MicOff else Icons.Default.Mic,
            label = if (callState.isMuted) "بی‌صدا" else "میکروفون",
            bgColor = if (callState.isMuted) Color.White else Color(0xFF334155),
            iconTint = if (callState.isMuted) CallDarkTop else Color.White,
            onClick = onToggleMute,
            testTag = "call_mute_btn",
          )
        }
        CallRoundActionButton(
          icon = if (callState.isVideoOn) Icons.Default.Videocam else Icons.Default.VideocamOff,
          label = if (callState.isVideoOn) "تصویر" else "دوربین",
          bgColor = if (callState.isVideoOn) CallGreen else Color(0xFF334155),
          onClick = onToggleVideo,
          testTag = "call_video_btn",
        )
        if (callState.isVideoOn) {
          CallRoundActionButton(
            icon = Icons.Default.Cameraswitch,
            label = "چرخش",
            bgColor = Color(0xFF334155),
            onClick = onSwitchCamera,
            testTag = "call_switch_camera_btn",
          )
        }
        CallRoundActionButton(
          icon =
            if (callState.isSpeakerOn) Icons.AutoMirrored.Filled.VolumeUp
            else Icons.Default.VolumeOff,
          label = if (callState.isSpeakerOn) "بلندگو" else "گوشی",
          bgColor = if (callState.isSpeakerOn) Color(0xFF2563EB) else Color(0xFF334155),
          onClick = onToggleSpeaker,
          testTag = "call_speaker_btn",
        )
        CallRoundActionButton(
          icon = Icons.Default.CallEnd,
          label = "پایان",
          bgColor = CallRed,
          onClick = { onHangup(callState.isAdmin && !callState.isGroupOrChannel) },
          testTag = "call_hangup_btn",
        )
      }
      if (callState.isAdmin && callState.isGroupOrChannel) {
        Spacer(Modifier.height(8.dp))
        TextButton(
          onClick = { onHangup(true) },
          modifier = Modifier.testTag("call_end_for_all_btn"),
        ) {
          Text("پایان تماس برای همه", color = Color(0xFFFCA5A5), fontSize = 12.sp)
        }
      }
    }
  }

  if (showParticipantsSheet) {
    ModalBottomSheet(
      onDismissRequest = { showParticipantsSheet = false },
      sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
      Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "شرکت‌کنندگان (${callState.participants.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          IconButton(onClick = { showParticipantsSheet = false }) {
            Icon(Icons.Default.Close, contentDescription = "بستن")
          }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(
          modifier = Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 340.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(callState.participants, key = { it.userId }) { p ->
            CallParticipantRow(
              participant = p,
              isAdmin = callState.isAdmin,
              myUserId = callState.myUserId,
              onAllowSpeak = { allow -> onAllowSpeak(p.userId, allow) },
              onKickClick = { kickConfirmTarget = p },
            )
          }
        }
        Spacer(Modifier.height(16.dp))
      }
    }
  }

  kickConfirmTarget?.let { target ->
    AlertDialog(
      onDismissRequest = { kickConfirmTarget = null },
      title = { Text("حذف از تماس") },
      text = {
        Text(
          "آیا مطمئن هستید که می‌خواهید ${target.fullName.ifBlank { target.username.orEmpty() }} را از این تماس حذف کنید؟"
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onKickParticipant(target.userId)
            kickConfirmTarget = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = CallRed, contentColor = Color.White),
          modifier = Modifier.testTag("confirm_kick_participant_btn"),
        ) {
          Text("حذف")
        }
      },
      dismissButton = {
        TextButton(onClick = { kickConfirmTarget = null }) {
          Text("لغو")
        }
      },
    )
  }
}

@Composable
private fun CallParticipantRow(
  participant: CallParticipantDto,
  isAdmin: Boolean,
  myUserId: Long,
  onAllowSpeak: (Boolean) -> Unit,
  onKickClick: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape = RoundedCornerShape(12.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.weight(1f),
      ) {
        CardinalAvatar(
          title = participant.fullName.ifBlank { participant.username.orEmpty() },
          avatarUrl = participant.avatarUrl,
          avatarColor = null,
          size = 40.dp,
        )
        Column {
          Text(
            text = participant.fullName.ifBlank { participant.username.orEmpty() },
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text =
              when {
                participant.handRaised -> "دست بلند کرده"
                !participant.canSpeak -> "شنونده"
                participant.isMuted -> "بی‌صدا"
                else -> "در حال صحبت"
              },
            style = MaterialTheme.typography.labelSmall,
            color = if (participant.handRaised) Color(0xFFD97706) else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      val canModerate =
        isAdmin &&
          participant.userId != myUserId &&
          participant.chatRole != "owner" &&
          participant.role != "owner"
      if (canModerate) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          TextButton(onClick = { onAllowSpeak(!participant.canSpeak) }) {
            Text(if (participant.canSpeak) "شنونده" else "اجازه صحبت", fontSize = 12.sp)
          }
          IconButton(
            onClick = onKickClick,
            modifier = Modifier.testTag("kick_participant_${participant.userId}"),
          ) {
            Icon(
              Icons.Default.PersonRemove,
              contentDescription = "حذف از تماس",
              tint = CallRed,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun CallRoundActionButton(
  icon: ImageVector,
  label: String,
  bgColor: Color,
  iconTint: Color = Color.White,
  onClick: () -> Unit,
  testTag: String,
) {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Surface(
      color = bgColor,
      shape = CircleShape,
      modifier = Modifier.size(56.dp).clickable(onClick = onClick).testTag(testTag),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = label, tint = iconTint, modifier = Modifier.size(26.dp))
      }
    }
    Spacer(Modifier.height(6.dp))
    Text(text = label, color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp)
  }
}

@Composable
private fun MiniCallTimerText(
  phase: CallPhase,
  fallbackDurationSec: Long,
  durationSecFlow: StateFlow<Long>?,
) {
  val sec =
    if (durationSecFlow != null) durationSecFlow.collectAsStateWithLifecycle().value
    else fallbackDurationSec
  Text(
    text = if (phase == CallPhase.ACTIVE) formatCallDuration(sec) else "در حال اتصال...",
    fontSize = 11.sp,
    color = Color.White.copy(alpha = 0.85f),
    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
  )
}

@Composable
private fun CallTimerLabel(
  phase: CallPhase,
  fallbackDurationSec: Long,
  durationSecFlow: StateFlow<Long>?,
) {
  val sec =
    if (durationSecFlow != null) durationSecFlow.collectAsStateWithLifecycle().value
    else fallbackDurationSec
  Text(
    text =
      if (phase == CallPhase.ACTIVE) {
        "${formatCallDuration(sec)} • P2P"
      } else {
        "در حال اتصال..."
      },
    color = Color.White.copy(alpha = 0.75f),
    fontSize = 12.sp,
    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
  )
}

@Composable
private fun AudioCallStatusLabel(
  phase: CallPhase,
  fallbackDurationSec: Long,
  durationSecFlow: StateFlow<Long>?,
) {
  val sec =
    if (durationSecFlow != null) durationSecFlow.collectAsStateWithLifecycle().value
    else fallbackDurationSec
  Text(
    text =
      when (phase) {
        CallPhase.RINGING_OUTGOING -> "در حال زنگ خوردن..."
        CallPhase.CONNECTING -> "در حال برقراری ارتباط..."
        CallPhase.ACTIVE -> formatCallDuration(sec)
        else -> ""
      },
    color = Color.White.copy(alpha = 0.78f),
    fontSize = 15.sp,
    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
  )
}

@Composable
private fun CallVideoStage(
  isGroupOrChannel: Boolean,
  firstRemoteVideoTrack: VideoTrack?,
  localVideoTrack: VideoTrack?,
  eglBaseContext: EglBase.Context?,
  participants: List<CallParticipantDto>,
  isVideoOn: Boolean,
  isFrontCamera: Boolean,
  remoteVideoFill: Boolean,
  onToggleRemoteVideoFill: () -> Unit,
  getRemoteVideoTrack: (Long) -> VideoTrack?,
) {
  Box(modifier = Modifier.fillMaxSize()) {
    if (!isGroupOrChannel && firstRemoteVideoTrack != null && eglBaseContext != null) {
      val scalingType =
        if (remoteVideoFill) RendererCommon.ScalingType.SCALE_ASPECT_FILL
        else RendererCommon.ScalingType.SCALE_ASPECT_FIT
      key("remote_video_stage") {
        WebRtcVideoView(
          videoTrack = firstRemoteVideoTrack,
          eglContext = eglBaseContext,
          mirror = false,
          isOverlay = false,
          scalingType = scalingType,
          modifier = Modifier.fillMaxSize(),
        )
      }
      IconButton(
        onClick = onToggleRemoteVideoFill,
        modifier =
          Modifier.align(Alignment.BottomStart)
            .padding(start = 16.dp, bottom = 148.dp)
            .background(Color.Black.copy(alpha = 0.45f), CircleShape)
            .testTag("call_video_scale_toggle"),
      ) {
        Icon(
          imageVector =
            if (remoteVideoFill) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
          contentDescription = if (remoteVideoFill) "نمایش کامل تصویر" else "پر کردن صفحه",
          tint = Color.White,
        )
      }
    } else if (isGroupOrChannel) {
      Column(
        modifier = Modifier.fillMaxSize().padding(top = 72.dp, bottom = 128.dp, start = 12.dp, end = 12.dp),
      ) {
        LazyVerticalGrid(
          columns = GridCells.Adaptive(minSize = 140.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxSize(),
        ) {
          items(participants, key = { it.userId }) { p ->
            val remoteTrack = getRemoteVideoTrack(p.userId)
            Surface(
              color = Color.White.copy(alpha = 0.08f),
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.height(172.dp).fillMaxWidth(),
            ) {
              Box(contentAlignment = Alignment.Center) {
                if (remoteTrack != null && p.isVideoOn && eglBaseContext != null) {
                  key(p.userId, eglBaseContext) {
                    WebRtcVideoView(
                      videoTrack = remoteTrack,
                      eglContext = eglBaseContext,
                      mirror = false,
                      isOverlay = false,
                      modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)),
                    )
                  }
                } else {
                  CardinalAvatar(
                    title = p.fullName.ifBlank { p.username.orEmpty() },
                    avatarUrl = p.avatarUrl,
                    avatarColor = null,
                    size = 64.dp,
                  )
                }
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                  modifier =
                    Modifier
                      .align(Alignment.BottomStart)
                      .padding(8.dp)
                      .clip(RoundedCornerShape(8.dp))
                      .background(Color.Black.copy(alpha = 0.55f))
                      .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                  if (p.handRaised) {
                    Icon(
                      Icons.Default.PanTool,
                      contentDescription = "دست بلند",
                      tint = Color(0xFFFBBF24),
                      modifier = Modifier.size(13.dp),
                    )
                  }
                  if (p.isMuted || !p.canSpeak) {
                    Icon(
                      Icons.Default.MicOff,
                      contentDescription = "بی‌صدا",
                      tint = Color(0xFFFCA5A5),
                      modifier = Modifier.size(13.dp),
                    )
                  }
                  Text(
                    text = p.fullName.ifBlank { p.username.orEmpty() },
                    color = Color.White,
                    fontSize = 11.sp,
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

    // Local camera PiP — use a plain transparent Box (no opaque Surface/Compose clip) so SurfaceViewRenderer
    // handles rounded clipping natively via ViewOutlineProvider without fighting Compose graphics layers.
    if (isVideoOn && localVideoTrack != null && eglBaseContext != null) {
      Box(
        modifier =
          Modifier
            .align(Alignment.TopEnd)
            .padding(top = 74.dp, end = 16.dp)
            .size(width = 104.dp, height = 144.dp),
      ) {
        WebRtcVideoView(
          videoTrack = localVideoTrack,
          eglContext = eglBaseContext,
          mirror = isFrontCamera,
          isOverlay = true,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }
  }
}

private class HoldLastFrameSink(private val delegate: VideoSink) : VideoSink {
  @Volatile private var hasValidFrame = false
  @Volatile private var lastValidFrameTimeMs = 0L

  override fun onFrame(frame: VideoFrame?) {
    if (frame == null) return
    val buffer = frame.buffer ?: return
    val width = buffer.width
    val height = buffer.height
    if (width < 16 || height < 16) return

    val now = SystemClock.elapsedRealtime()
    if (buffer is VideoFrame.I420Buffer && isLikelyBlankBlackFrame(buffer, width, height)) {
      if (hasValidFrame && (now - lastValidFrameTimeMs) < 2500L) {
        // Hold the last valid frame on screen instead of flashing a flushed/black decoder buffer.
        return
      }
    } else {
      hasValidFrame = true
      lastValidFrameTimeMs = now
    }
    runCatching { delegate.onFrame(frame) }
  }

  private fun isLikelyBlankBlackFrame(
    buffer: VideoFrame.I420Buffer,
    width: Int,
    height: Int,
  ): Boolean {
    val yData = buffer.dataY ?: return false
    val stride = buffer.strideY
    val limit = yData.limit()
    if (stride <= 0 || limit <= 0) return false
    val rowSteps = 4
    val colSteps = 4
    for (r in 0 until rowSteps) {
      val y = ((r + 1) * height) / (rowSteps + 1)
      val rowOffset = y * stride
      for (c in 0 until colSteps) {
        val x = ((c + 1) * width) / (colSteps + 1)
        val idx = rowOffset + x
        if (idx < 0 || idx >= limit) return false
        val luma = yData.get(idx).toInt() and 0xFF
        if (luma > 18) return false
      }
    }
    return true
  }
}

private class SurfaceRendererHolder(
  var renderer: SurfaceViewRenderer? = null,
  var sink: HoldLastFrameSink? = null,
  var attachedTrack: VideoTrack? = null,
  var lastMirror: Boolean? = null,
  var lastScalingType: RendererCommon.ScalingType? = null,
  var released: Boolean = false,
) {
  fun releaseOnce() {
    if (released) return
    released = true
    val r = renderer
    val s = sink
    val prev = attachedTrack
    if (prev != null && s != null) {
      runCatching { prev.removeSink(s) }
    }
    attachedTrack = null
    sink = null
    if (r != null) {
      runCatching { r.release() }
    }
    renderer = null
    lastMirror = null
    lastScalingType = null
  }
}

@Composable
fun WebRtcVideoView(
  videoTrack: VideoTrack,
  eglContext: EglBase.Context,
  mirror: Boolean,
  isOverlay: Boolean = false,
  scalingType: RendererCommon.ScalingType = RendererCommon.ScalingType.SCALE_ASPECT_FILL,
  modifier: Modifier = Modifier,
) {
  key(eglContext, isOverlay) {
    val holder = remember(eglContext, isOverlay) { SurfaceRendererHolder() }

    DisposableEffect(eglContext, isOverlay) {
      onDispose {
        holder.releaseOnce()
      }
    }

    AndroidView(
      factory = { ctx ->
        SurfaceViewRenderer(ctx).apply {
          setZOrderMediaOverlay(isOverlay)
          setZOrderOnTop(false)
          if (isOverlay) {
            runCatching {
              this@apply.getHolder().setFormat(android.graphics.PixelFormat.TRANSLUCENT)
              val cornerPx = 14f * ctx.resources.displayMetrics.density
              outlineProvider =
                object : ViewOutlineProvider() {
                  override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, cornerPx)
                  }
                }
              clipToOutline = true
            }
          }
          runCatching { init(eglContext, null) }
          // Keep hardware scaler disabled to avoid SurfaceHolder setFixedSize() reallocations (black flashes)
          // when adaptive bitrate changes incoming frame resolution.
          setEnableHardwareScaler(false)
          setScalingType(scalingType)
          setMirror(mirror)
          val frameSink = HoldLastFrameSink(this)
          holder.renderer = this
          holder.sink = frameSink
          holder.lastMirror = mirror
          holder.lastScalingType = scalingType
          holder.attachedTrack = videoTrack
          holder.released = false
          runCatching { videoTrack.addSink(frameSink) }
        }
      },
      update = { renderer ->
        if (holder.released) return@AndroidView
        if (holder.lastMirror != mirror) {
          renderer.setMirror(mirror)
          holder.lastMirror = mirror
        }
        if (holder.lastScalingType != scalingType) {
          renderer.setScalingType(scalingType)
          holder.lastScalingType = scalingType
        }
        val frameSink = holder.sink ?: return@AndroidView
        val prev = holder.attachedTrack
        if (prev !== videoTrack) {
          if (prev != null) {
            runCatching { prev.removeSink(frameSink) }
          }
          holder.attachedTrack = videoTrack
          // Do NOT call renderer.clearImage() so the last valid frame stays on screen without a black flash.
          runCatching { videoTrack.addSink(frameSink) }
        }
      },
      onRelease = {
        holder.releaseOnce()
      },
      modifier = modifier,
    )
  }
}
