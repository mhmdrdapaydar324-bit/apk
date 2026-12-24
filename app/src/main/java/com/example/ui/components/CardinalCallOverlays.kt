package com.example.ui.components

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.os.Handler
import android.os.Looper
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.call.ActiveCallUiState
import com.example.call.CallPhase
import com.example.data.model.CallParticipantDto
import com.example.data.model.CallSummaryDto
import org.webrtc.EglBase
import org.webrtc.EglRenderer
import org.webrtc.GlRectDrawer
import org.webrtc.RendererCommon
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
          Text(
            text =
              if (callState.phase == CallPhase.ACTIVE) formatCallDuration(callState.durationSec)
              else "در حال اتصال...",
            fontSize = 11.sp,
            color = Color.White.copy(alpha = 0.85f),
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
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.fillMaxSize().padding(vertical = 48.dp, horizontal = 24.dp),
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
) {
  var showParticipantsSheet by remember { mutableStateOf(false) }
  var kickConfirmTarget by remember { mutableStateOf<CallParticipantDto?>(null) }
  var remoteVideoFill by remember { mutableStateOf(false) }

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(Brush.verticalGradient(listOf(CallDarkTop, CallDarkBottom)))
        .statusBarsPadding()
        .navigationBarsPadding()
        .testTag("active_call_screen"),
  ) {
    // Video surface or participant stage
    if (!callState.isGroupOrChannel && firstRemoteVideoTrack != null && eglBaseContext != null) {
      val scalingType =
        if (remoteVideoFill) RendererCommon.ScalingType.SCALE_ASPECT_FILL
        else RendererCommon.ScalingType.SCALE_ASPECT_FIT
      WebRtcVideoView(
        videoTrack = firstRemoteVideoTrack,
        eglContext = eglBaseContext,
        mirror = false,
        scalingType = scalingType,
        modifier = Modifier.fillMaxSize(),
      )
      IconButton(
        onClick = { remoteVideoFill = !remoteVideoFill },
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
    } else if (callState.isGroupOrChannel) {
      Column(
        modifier = Modifier.fillMaxSize().padding(top = 72.dp, bottom = 128.dp, start = 12.dp, end = 12.dp),
      ) {
        LazyVerticalGrid(
          columns = GridCells.Adaptive(minSize = 140.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxSize(),
        ) {
          items(callState.participants, key = { it.userId }) { p ->
            val remoteTrack = getRemoteVideoTrack(p.userId)
            Surface(
              color = Color.White.copy(alpha = 0.08f),
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.height(172.dp).fillMaxWidth(),
            ) {
              Box(contentAlignment = Alignment.Center) {
                if (remoteTrack != null && p.isVideoOn && eglBaseContext != null) {
                  WebRtcVideoView(
                    videoTrack = remoteTrack,
                    eglContext = eglBaseContext,
                    mirror = false,
                    isOverlay = false,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)),
                  )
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
    } else {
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
        Text(
          text =
            when (callState.phase) {
              CallPhase.RINGING_OUTGOING -> "در حال زنگ خوردن..."
              CallPhase.CONNECTING -> "در حال برقراری ارتباط..."
              CallPhase.ACTIVE -> formatCallDuration(callState.durationSec)
              else -> ""
            },
          color = Color.White.copy(alpha = 0.78f),
          fontSize = 15.sp,
        )
      }
    }

    // Local camera PiP
    if (callState.isVideoOn && localVideoTrack != null && eglBaseContext != null) {
      Surface(
        shape = RoundedCornerShape(14.dp),
        shadowElevation = 0.dp,
        modifier =
          Modifier
            .align(Alignment.TopEnd)
            .padding(top = 74.dp, end = 16.dp)
            .size(width = 104.dp, height = 144.dp),
      ) {
        WebRtcVideoView(
          videoTrack = localVideoTrack,
          eglContext = eglBaseContext,
          mirror = callState.isFrontCamera,
          isOverlay = true,
          modifier = Modifier.fillMaxSize(),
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
        Text(
          text =
            if (callState.phase == CallPhase.ACTIVE) {
              "${formatCallDuration(callState.durationSec)} • P2P"
            } else {
              "در حال اتصال..."
            },
          color = Color.White.copy(alpha = 0.75f),
          fontSize = 12.sp,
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
          modifier = Modifier.fillMaxWidth().height(340.dp),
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

private class CardinalVideoTextureView(
  context: android.content.Context,
  private val eglContext: EglBase.Context,
  initialMirror: Boolean,
  initialScalingType: RendererCommon.ScalingType,
) : TextureView(context), TextureView.SurfaceTextureListener, VideoSink {
  private val eglRenderer = EglRenderer("CardinalTexVideo")
  private val mainHandler = Handler(Looper.getMainLooper())
  private var initialized = false
  private var mirror = initialMirror
  private var scalingType = initialScalingType
  @Volatile private var frameWidth = 0
  @Volatile private var frameHeight = 0

  init {
    isOpaque = true
    surfaceTextureListener = this
    runCatching {
      eglRenderer.init(eglContext, EglBase.CONFIG_PLAIN, GlRectDrawer())
      eglRenderer.setMirror(mirror)
      eglRenderer.setLayoutAspectRatio(0f)
      initialized = true
    }
    if (isAvailable) {
      surfaceTexture?.let { st ->
        runCatching { eglRenderer.createEglSurface(st) }
      }
    }
  }

  fun updateMirror(nextMirror: Boolean) {
    if (mirror == nextMirror) return
    mirror = nextMirror
    if (initialized) {
      runCatching { eglRenderer.setMirror(mirror) }
    }
  }

  fun updateScalingType(nextScalingType: RendererCommon.ScalingType) {
    if (scalingType == nextScalingType) return
    scalingType = nextScalingType
    applyTransform()
  }

  override fun onFrame(frame: VideoFrame) {
    if (!initialized) return
    val w = frame.rotatedWidth
    val h = frame.rotatedHeight
    if (w > 0 && h > 0 && (w != frameWidth || h != frameHeight)) {
      frameWidth = w
      frameHeight = h
      mainHandler.post { applyTransform() }
    }
    eglRenderer.onFrame(frame)
  }

  override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
    super.onSizeChanged(w, h, oldw, oldh)
    applyTransform()
  }

  private fun applyTransform() {
    val vw = width.toFloat()
    val vh = height.toFloat()
    val fw = frameWidth.toFloat()
    val fh = frameHeight.toFloat()
    if (vw <= 0f || vh <= 0f || fw <= 0f || fh <= 0f) return
    val viewAspect = vw / vh
    val frameAspect = fw / fh
    val scaleX: Float
    val scaleY: Float
    if (scalingType == RendererCommon.ScalingType.SCALE_ASPECT_FILL) {
      if (frameAspect > viewAspect) {
        scaleX = frameAspect / viewAspect
        scaleY = 1f
      } else {
        scaleX = 1f
        scaleY = viewAspect / frameAspect
      }
    } else {
      if (frameAspect > viewAspect) {
        scaleX = 1f
        scaleY = viewAspect / frameAspect
      } else {
        scaleX = frameAspect / viewAspect
        scaleY = 1f
      }
    }
    val matrix = Matrix()
    matrix.setScale(scaleX, scaleY, vw / 2f, vh / 2f)
    setTransform(matrix)
  }

  override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
    if (initialized) {
      runCatching { eglRenderer.createEglSurface(surface) }
    }
    applyTransform()
  }

  override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
    applyTransform()
  }

  override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
    if (initialized) {
      runCatching { eglRenderer.releaseEglSurface {} }
    }
    return true
  }

  override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}

  fun releaseRenderer() {
    if (!initialized) return
    initialized = false
    mainHandler.removeCallbacksAndMessages(null)
    runCatching { eglRenderer.releaseEglSurface {} }
    runCatching { eglRenderer.release() }
  }
}

@Composable
private fun WebRtcVideoView(
  videoTrack: VideoTrack,
  eglContext: EglBase.Context,
  mirror: Boolean,
  isOverlay: Boolean = false,
  scalingType: RendererCommon.ScalingType = RendererCommon.ScalingType.SCALE_ASPECT_FILL,
  modifier: Modifier = Modifier,
) {
  key(eglContext) {
    val attachedTrackHolder = remember { arrayOfNulls<VideoTrack>(1) }
    AndroidView(
      factory = { ctx ->
        CardinalVideoTextureView(
          context = ctx,
          eglContext = eglContext,
          initialMirror = mirror,
          initialScalingType = scalingType,
        ).apply {
          attachedTrackHolder[0] = videoTrack
          runCatching { videoTrack.addSink(this) }
        }
      },
      update = { view ->
        view.updateMirror(mirror)
        view.updateScalingType(scalingType)
        val prev = attachedTrackHolder[0]
        if (prev !== videoTrack) {
          if (prev != null) {
            runCatching { prev.removeSink(view) }
          }
          attachedTrackHolder[0] = videoTrack
          runCatching { videoTrack.addSink(view) }
        }
      },
      onRelease = { view ->
        val prev = attachedTrackHolder[0]
        if (prev != null) {
          runCatching { prev.removeSink(view) }
        }
        attachedTrackHolder[0] = null
        view.releaseRenderer()
      },
      modifier = modifier,
    )
  }
}
