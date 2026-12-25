package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.ChatDto
import com.example.data.model.MessageDto
import com.example.data.remote.ApiResult
import com.example.ui.theme.LocalCardinalColors
import com.example.ui.theme.OnlineEmerald
import com.example.util.Formatters
import com.example.util.GlassButtonParser
import com.example.util.effectiveIsVerifiedBlue
import com.example.util.isSavedChat
import com.example.util.isSupportBotChat

/**
 * Silent Ghost Peek Preview dialog opened by long-pressing a chat avatar on HomeScreen.
 * Fetches the latest 25 messages with `peek=1` without marking read, updating delivery,
 * clearing unread badges, or registering channel views.
 */
@Composable
fun ChatPeekPreviewDialog(
  chat: ChatDto,
  isPeerOnline: Boolean,
  unreadCountHint: Int,
  loadCachedMessages: suspend (Long) -> List<MessageDto>,
  fetchPeekMessages: suspend (Long) -> ApiResult<com.example.data.model.MessagesResponseDto>,
  onOpenChat: () -> Unit,
  onMarkRead: () -> Unit,
  onToggleMute: () -> Unit,
  onDismiss: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  val title = remember(chat) { Formatters.chatDisplayTitle(chat) }
  val isSupportBot = chat.isSupportBotChat()
  val isSaved = chat.isSavedChat()
  val isVerifiedBlue = isSupportBot || isSaved || chat.effectiveIsVerifiedBlue()
  val isPremiumYellow =
    remember(chat.isPremiumYellow, chat.yellowBadgeExpiresAt, chat.peer?.isPremiumYellow, chat.peer?.yellowBadgeExpiresAt) {
      val raw = !isSaved && (chat.isPremiumYellow || chat.peer?.isPremiumYellow == true)
      val exp = chat.peer?.yellowBadgeExpiresAt ?: chat.yellowBadgeExpiresAt
      Formatters.isYellowBadgeActive(raw, exp)
    }
  val isPremiumRed =
    remember(chat.type, chat.isPremiumRed, chat.redBadgeExpiresAt, chat.peer?.isPremiumRed, chat.peer?.redBadgeExpiresAt) {
      chat.type == "private" &&
        !isSaved &&
        !isSupportBot &&
        Formatters.isRedBadgeActive(
          chat.isPremiumRed || (chat.peer?.isPremiumRed == true),
          chat.peer?.redBadgeExpiresAt ?: chat.redBadgeExpiresAt,
        )
    }

  var messages by remember(chat.id) { mutableStateOf<List<MessageDto>>(emptyList()) }
  var isLoading by remember(chat.id) { mutableStateOf(true) }
  var errorMsg by remember(chat.id) { mutableStateOf<String?>(null) }
  var authoritativeLastReadId by remember(chat.id) { mutableStateOf(chat.lastReadMessageId) }
  var authoritativeUnread by remember(chat.id) { mutableStateOf(unreadCountHint.coerceAtLeast(chat.unreadCount)) }

  LaunchedEffect(chat.id) {
    // Frame 0: show cached messages instantly while silently fetching peek=1
    val cached = loadCachedMessages(chat.id)
    if (cached.isNotEmpty()) {
      messages = cached
      isLoading = false
    }
    when (val res = fetchPeekMessages(chat.id)) {
      is ApiResult.Success -> {
        messages = res.data.messages.distinctBy { it.id }.sortedByDescending { it.id }.take(25)
        res.data.myLastReadMessageId?.let { authoritativeLastReadId = it }
        res.data.myUnreadCount?.let { authoritativeUnread = it }
        errorMsg = null
      }
      is ApiResult.Error -> {
        if (messages.isEmpty()) errorMsg = res.message
      }
    }
    isLoading = false
  }

  val unreadDividerIndex =
    remember(messages, authoritativeLastReadId, authoritativeUnread) {
      val cursor = authoritativeLastReadId ?: 0L
      if (authoritativeUnread <= 0 || cursor <= 0L || messages.isEmpty()) -1
      else {
        // messages are newest-first (index 0 = newest) in reverseLayout LazyColumn
        messages.indexOfLast { !it.isMine && it.id > cursor }
      }
    }

  val cardBg = if (extColors.isDark) Color(0xFF141A24) else Color.White
  val cardBorder = if (extColors.isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.08f)

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(Color.Black.copy(alpha = if (extColors.isDark) 0.68f else 0.50f))
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onDismiss,
          )
          .padding(horizontal = 18.dp, vertical = 28.dp),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .widthIn(max = 420.dp)
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null,
              onClick = {},
            ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(22.dp),
          color = cardBg,
          border = BorderStroke(0.75.dp, cardBorder),
          shadowElevation = 12.dp,
          modifier = Modifier.fillMaxWidth().testTag("peek_preview_card"),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            // Header
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .background(extColors.topBarBackground)
                  .padding(horizontal = 14.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              CardinalAvatar(
                title = title,
                avatarUrl = chat.avatarUrl?.ifBlank { null } ?: chat.peer?.avatarUrl?.ifBlank { null },
                avatarColor = chat.avatarColor?.ifBlank { null } ?: chat.peer?.avatarColor?.ifBlank { null },
                avatarIsHeavy = chat.avatarIsHeavy || (chat.peer?.avatarIsHeavy == true),
                isOnline = chat.type == "private" && !isSupportBot && isPeerOnline,
                isSavedMessages = isSaved,
                isSupportBot = isSupportBot,
                ringStyle = resolveAvatarRingStyle(isVerifiedBlue, isPremiumYellow, isSaved, isSupportBot),
                size = 42.dp,
                onlineBorderColor = extColors.topBarBackground,
              )
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = extColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                  )
                  VerifiedBadgesRow(isVerifiedBlue, isPremiumYellow, badgeSize = 14.dp, isPremiumRed = isPremiumRed)
                }
                Text(
                  text =
                    when {
                      chat.type == "channel" -> "${Formatters.formatInt(chat.memberCount)} مشترک"
                      chat.type == "group" -> "${Formatters.formatInt(chat.memberCount)} عضو"
                      isPeerOnline -> "آنلاین"
                      else -> "گفت‌وگوی خصوصی"
                    },
                  style = MaterialTheme.typography.labelSmall,
                  color = if (chat.type == "private" && isPeerOnline) OnlineEmerald else extColors.textSecondary,
                )
              }
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = extColors.accentSoft,
                border = BorderStroke(0.5.dp, extColors.accent.copy(alpha = 0.3f)),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(
                    imageVector = Icons.Outlined.VisibilityOff,
                    contentDescription = null,
                    tint = extColors.accentText,
                    modifier = Modifier.size(13.dp),
                  )
                  Text(
                    text = "پیش‌نمایش بدون سین",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = extColors.accentText,
                    maxLines = 1,
                  )
                }
              }
            }

            HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)

            // Message preview canvas
            Box(
              modifier =
                Modifier.fillMaxWidth()
                  .heightIn(min = 190.dp, max = 380.dp)
                  .background(extColors.chatCanvasStart),
            ) {
              when {
                isLoading && messages.isEmpty() -> {
                  CircularProgressIndicator(
                    color = extColors.accent,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(28.dp).align(Alignment.Center),
                  )
                }
                !errorMsg.isNullOrBlank() && messages.isEmpty() -> {
                  Text(
                    text = errorMsg.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = extColors.textSecondary,
                    modifier = Modifier.align(Alignment.Center).padding(20.dp),
                  )
                }
                messages.isEmpty() -> {
                  Text(
                    text = "هنوز پیامی در این گفت‌وگو نیست.",
                    style = MaterialTheme.typography.bodySmall,
                    color = extColors.textSecondary,
                    modifier = Modifier.align(Alignment.Center).padding(20.dp),
                  )
                }
                else -> {
                  LazyColumn(
                    reverseLayout = true,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    itemsIndexed(messages, key = { _, m -> m.id }) { index, msg ->
                      Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                      ) {
                        PeekMessageBubble(
                          message = msg,
                          showSenderName = chat.type == "group" && !msg.isMine,
                        )
                        if (index == unreadDividerIndex) {
                          Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = extColors.datePillBg,
                            modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 2.dp),
                          ) {
                            Text(
                              text = "${Formatters.formatInt(authoritativeUnread)} پیام خوانده‌نشده",
                              fontSize = 11.sp,
                              fontWeight = FontWeight.Medium,
                              color = Color.White,
                              modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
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
        }

        // Bottom floating pill actions
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = cardBg,
          border = BorderStroke(0.75.dp, cardBorder),
          shadowElevation = 10.dp,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            PeekActionRow(
              icon = Icons.AutoMirrored.Outlined.OpenInNew,
              label = "باز کردن گفت‌وگو",
              tint = extColors.accentText,
              onClick = onOpenChat,
              testTag = "peek_open_chat_btn",
            )
            if (authoritativeUnread > 0) {
              HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
              PeekActionRow(
                icon = Icons.Outlined.DoneAll,
                label = "سین زدن",
                tint = OnlineEmerald,
                onClick = onMarkRead,
                testTag = "peek_mark_read_btn",
              )
            }
            HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
            PeekActionRow(
              icon = if (chat.isMuted) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
              label = if (chat.isMuted) "باصدا کردن" else "بی‌صدا کردن",
              tint = extColors.textPrimary,
              onClick = onToggleMute,
              testTag = "peek_toggle_mute_btn",
            )
            HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
            PeekActionRow(
              icon = Icons.Outlined.Close,
              label = "بستن",
              tint = extColors.textSecondary,
              onClick = onDismiss,
              testTag = "peek_close_btn",
            )
          }
        }
      }
    }
  }
}

@Composable
private fun PeekMessageBubble(
  message: MessageDto,
  showSenderName: Boolean,
) {
  val extColors = LocalCardinalColors.current
  val isMine = message.isMine
  val bg = if (isMine) extColors.outgoingBubbleStart else extColors.incomingBubble
  val textColor = if (isMine) extColors.outgoingText else extColors.incomingText
  val metaColor = if (isMine) extColors.outgoingMeta else extColors.textDim
  val previewBody =
    remember(message.body, message.messageType, message.isDeleted) {
      when {
        message.isDeleted || message.messageType == "deleted" -> "این پیام حذف شده است"
        message.messageType == "poll" -> "📊 ${message.poll?.question ?: "نظرسنجی"}"
        else -> {
          val raw = message.body.orEmpty().trim()
          GlassButtonParser.formatPreview(raw).ifBlank {
            when (message.messageType) {
              "image" -> "تصویر"
              "video" -> "ویدیو"
              "voice", "audio" -> "پیام صوتی"
              "file", "document" -> "فایل"
              else -> "پیام"
            }
          }
        }
      }
    }
  val timeText = remember(message.createdAt) { Formatters.formatShortDateTime(message.createdAt) }

  Box(
    modifier = Modifier.fillMaxWidth(),
    contentAlignment = if (isMine) Alignment.CenterStart else Alignment.CenterEnd,
  ) {
    Surface(
      shape =
        RoundedCornerShape(
          topStart = 15.dp,
          topEnd = 15.dp,
          bottomStart = if (isMine) 5.dp else 15.dp,
          bottomEnd = if (isMine) 15.dp else 5.dp,
        ),
      color = bg,
      border =
        if (!isMine && extColors.isDark) BorderStroke(0.5.dp, Color.White.copy(alpha = 0.06f))
        else null,
      modifier = Modifier.widthIn(max = 280.dp),
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        if (showSenderName && !message.sender?.fullName.isNullOrBlank()) {
          Text(
            text = message.sender?.fullName.orEmpty(),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = extColors.accentText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Text(
          text = previewBody,
          style = MaterialTheme.typography.bodyMedium,
          color = textColor,
          maxLines = 6,
          overflow = TextOverflow.Ellipsis,
        )
        if (timeText.isNotEmpty()) {
          Text(
            text = timeText,
            fontSize = 10.sp,
            color = metaColor,
            modifier = Modifier.align(Alignment.End),
          )
        }
      }
    }
  }
}

@Composable
private fun PeekActionRow(
  icon: ImageVector,
  label: String,
  tint: Color,
  onClick: () -> Unit,
  testTag: String,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = 48.dp)
        .clickable(onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 10.dp)
        .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = tint,
      modifier = Modifier.size(20.dp),
    )
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.Medium,
      color = tint,
    )
  }
}
