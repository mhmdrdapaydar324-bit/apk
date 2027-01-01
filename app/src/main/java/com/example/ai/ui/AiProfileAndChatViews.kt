package com.example.ai.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ai.data.local.AiCharacterEntity
import com.example.ai.data.local.AiMessageEntity
import com.example.ai.data.remote.HushyarNetworkClient
import com.example.ai.data.remote.HushyarTranslator
import com.example.ai.data.remote.PolyBuzzApiClient
import com.example.ui.components.CardinalAlertDialog
import com.example.ui.theme.LocalCardinalColors
import com.example.util.Formatters

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AiCharacterProfileView(
  state: HushyarUiState,
  onBack: () -> Unit,
  onToggleFavorite: (AiCharacterEntity) -> Unit,
  onStartChat: (String) -> Unit,
) {
  val extColors = LocalCardinalColors.current
  val character = state.profileCharacter
  var showOriginalBrief by remember(character?.secretSceneId) { mutableStateOf(false) }

  Box(modifier = Modifier.fillMaxSize().background(extColors.listBackground)) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 700.dp)
        .align(Alignment.TopCenter),
    ) {
      Surface(color = extColors.topBarBackground, shadowElevation = 1.dp) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(onClick = onBack, modifier = Modifier.testTag("ai_profile_back_button")) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "بازگشت", tint = extColors.textPrimary)
          }
          Text(
            text = character?.sceneName ?: "پروفایل شخصیت",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = extColors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          if (character != null) {
            IconButton(
              onClick = { onToggleFavorite(character) },
              modifier = Modifier.testTag("ai_profile_favorite_button"),
            ) {
              Icon(
                imageVector = if (character.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                contentDescription = "ذخیره‌سازی",
                tint = if (character.isFavorite) Color(0xFFF59E0B) else extColors.textSecondary,
              )
            }
          }
        }
      }

      if (state.isLoadingProfileDetail) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = Color(0xFF6366F1))
      }

      if (character == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          if (state.profileError != null) {
            Text(state.profileError, color = extColors.textSecondary)
          } else {
            CircularProgressIndicator(color = Color(0xFF6366F1))
          }
        }
        return@Column
      }

      Column(
        modifier = Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // Cover + Avatar
        val safeCover = HushyarNetworkClient.safeHttpUrlOrNull(character.coverUrl)
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF6366F1).copy(alpha = 0.2f)),
        ) {
          if (safeCover != null) {
            AsyncImage(
              model = safeCover,
              contentDescription = character.sceneName,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          }
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(Color.Black.copy(alpha = 0.35f)),
          )
          Row(
            modifier = Modifier
              .align(Alignment.BottomStart)
              .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            AiCharacterAvatar(
              name = character.sceneName,
              imageUrl = character.avatarUrl ?: character.coverUrl,
              size = 72.dp,
              cornerRadius = 18.dp,
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text = character.sceneName,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              if (!character.oriSceneName.isNullOrBlank() && character.oriSceneName != character.sceneName) {
                Text(
                  text = character.oriSceneName,
                  style = MaterialTheme.typography.labelMedium,
                  color = Color.White.copy(alpha = 0.85f),
                )
              }
            }
          }
        }

        // Stats
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          ProfileStatCard(
            label = "گفتگوها",
            value = Formatters.formatInt(character.totalChatCnt),
            modifier = Modifier.weight(1f),
          )
          ProfileStatCard(
            label = "دنبال‌کنندگان",
            value = Formatters.formatInt(character.followedCnt),
            modifier = Modifier.weight(1f),
          )
        }

        // Start chat CTA (works even offline for existing chats)
        Button(
          onClick = { onStartChat(character.secretSceneId) },
          shape = RoundedCornerShape(16.dp),
          colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1), contentColor = Color.White),
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .testTag("ai_profile_start_chat_button"),
        ) {
          Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null)
          Spacer(modifier = Modifier.size(8.dp))
          Text("شروع گفتگو", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }

        // Tags
        val tags = remember(character.tagsJson) { PolyBuzzApiClient.parseTagsList(character.tagsJson) }
        if (tags.isNotEmpty()) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            tags.forEach { tag ->
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(0.75.dp, extColors.cardBorder.copy(alpha = 0.7f)),
              ) {
                Text(
                  text = "#$tag",
                  style = MaterialTheme.typography.labelSmall,
                  color = extColors.textSecondary,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
              }
            }
          }
        }

        // Brief with translation toggle
        val hasBrief = !character.brief.isNullOrBlank()
        val hasBriefFa = !character.briefFa.isNullOrBlank()
        if (hasBrief || hasBriefFa) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, extColors.cardBorder.copy(alpha = 0.65f)),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "درباره شخصیت",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  color = extColors.textPrimary,
                )
                if (hasBrief && hasBriefFa && character.brief != character.briefFa) {
                  TextButton(
                    onClick = { showOriginalBrief = !showOriginalBrief },
                    modifier = Modifier.heightIn(min = 48.dp),
                  ) {
                    Text(if (showOriginalBrief) "فارسی" else "متن اصلی")
                  }
                }
              }
              if (state.isTranslatingBrief) {
                Text(
                  text = "در حال ترجمه معرفی...",
                  style = MaterialTheme.typography.labelSmall,
                  color = extColors.accent,
                )
              }
              Text(
                text =
                  if (showOriginalBrief || !hasBriefFa) character.brief.orEmpty()
                  else character.briefFa.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = extColors.textPrimary,
                lineHeight = 22.sp,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ProfileStatCard(label: String, value: String, modifier: Modifier = Modifier) {
  val extColors = LocalCardinalColors.current
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(0.75.dp, extColors.cardBorder.copy(alpha = 0.65f)),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(text = value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = extColors.textPrimary)
      Text(text = label, style = MaterialTheme.typography.labelSmall, color = extColors.textSecondary)
    }
  }
}

@Composable
internal fun AiChatView(
  state: HushyarUiState,
  onBack: () -> Unit,
  onOpenProfile: (String) -> Unit,
  onExportChat: (String) -> Unit,
  onDeleteChat: (String) -> Unit,
  onCreateNewAccount: () -> Unit,
  onInputChange: (String) -> Unit,
  onSendMessage: () -> Unit,
  onStopStreaming: () -> Unit,
  onRetryEmptyReply: () -> Unit,
  onRegenerateLastBot: () -> Unit,
  onToggleOriginal: (Long) -> Unit,
  onRetryTranslation: (AiMessageEntity) -> Unit,
  onDeleteMessageConfirmed: (Long) -> Unit,
  onShowToast: (String) -> Unit,
) {
  val extColors = LocalCardinalColors.current
  @Suppress("DEPRECATION") val clipboard = LocalClipboardManager.current
  val character = state.activeChatCharacter
  val chatId = state.activeChatId.orEmpty()
  val listState = rememberLazyListState()

  var menuExpanded by remember { mutableStateOf(false) }
  var pendingDeleteMessage by remember { mutableStateOf<AiMessageEntity?>(null) }
  var showDeleteChatDialog by remember { mutableStateOf(false) }

  val totalItems = state.chatMessages.size + (if (state.isStreaming || state.isTranslatingReply) 1 else 0)
  LaunchedEffect(totalItems, state.streamingDisplayText.length) {
    if (totalItems > 0) {
      runCatching { listState.animateScrollToItem(totalItems - 1) }
    }
  }

  pendingDeleteMessage?.let { msg ->
    CardinalAlertDialog(
      onDismissRequest = { pendingDeleteMessage = null },
      title = { Text("حذف پیام") },
      text = {
        Text(
          if (msg.role == "user") {
            "با حذف این پیام، پاسخ ربات بلافاصله بعد از آن هم حذف می‌شود. ادامه می‌دهید؟"
          } else {
            "فقط همین پاسخ حذف خواهد شد. ادامه می‌دهید؟"
          },
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            val id = msg.id
            pendingDeleteMessage = null
            onDeleteMessageConfirmed(id)
          },
          modifier = Modifier.heightIn(min = 48.dp).testTag("ai_confirm_delete_message_button"),
        ) {
          Text("حذف", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeleteMessage = null }, modifier = Modifier.heightIn(min = 48.dp)) {
          Text("انصراف")
        }
      },
    )
  }

  if (showDeleteChatDialog && chatId.isNotEmpty()) {
    CardinalAlertDialog(
      onDismissRequest = { showDeleteChatDialog = false },
      title = { Text("حذف گفتگو") },
      text = { Text("تمام پیام‌های این گفتگو حذف می‌شوند، اما شخصیت ذخیره‌شده باقی می‌ماند.") },
      confirmButton = {
        TextButton(
          onClick = {
            showDeleteChatDialog = false
            onDeleteChat(chatId)
          },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text("حذف", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteChatDialog = false }, modifier = Modifier.heightIn(min = 48.dp)) {
          Text("انصراف")
        }
      },
    )
  }

  Box(modifier = Modifier.fillMaxSize().background(extColors.listBackground)) {
    // Faded character background image (~0.14f)
    val safeBg = HushyarNetworkClient.safeHttpUrlOrNull(character?.chatBgUrl ?: character?.coverUrl)
    if (safeBg != null) {
      AsyncImage(
        model = safeBg,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize().alpha(0.14f),
      )
    }

    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 760.dp)
        .align(Alignment.TopCenter)
        .imePadding(),
    ) {
      // Header
      Surface(color = extColors.topBarBackground.copy(alpha = 0.96f), shadowElevation = 2.dp) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(onClick = onBack, modifier = Modifier.testTag("ai_chat_back_button")) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "بازگشت", tint = extColors.textPrimary)
          }
          Row(
            modifier = Modifier
              .weight(1f)
              .clip(RoundedCornerShape(12.dp))
              .clickable { if (chatId.isNotEmpty()) onOpenProfile(chatId) }
              .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            AiCharacterAvatar(
              name = character?.sceneName ?: "شخصیت",
              imageUrl = character?.avatarUrl ?: character?.coverUrl,
              size = 40.dp,
              cornerRadius = 12.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = character?.sceneName ?: "گفتگو",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = extColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              val langFa = HushyarTranslator.langDisplayNameFa(state.activeChat?.conversationLang)
              Text(
                text = "زبان مکالمه: $langFa",
                style = MaterialTheme.typography.labelSmall,
                color = extColors.textSecondary,
                maxLines = 1,
              )
            }
          }
          Box {
            IconButton(
              onClick = { menuExpanded = true },
              modifier = Modifier.testTag("ai_chat_menu_button"),
            ) {
              Icon(Icons.Rounded.MoreVert, contentDescription = "منوی گفتگو", tint = extColors.textPrimary)
            }
            DropdownMenu(
              expanded = menuExpanded,
              onDismissRequest = { menuExpanded = false },
            ) {
              DropdownMenuItem(
                text = { Text("اطلاعات شخصیت") },
                onClick = {
                  menuExpanded = false
                  if (chatId.isNotEmpty()) onOpenProfile(chatId)
                },
              )
              DropdownMenuItem(
                text = { Text("خروجی گفتگو (.txt)") },
                onClick = {
                  menuExpanded = false
                  if (chatId.isNotEmpty()) onExportChat(chatId)
                },
              )
              DropdownMenuItem(
                text = { Text("حذف گفتگو", color = MaterialTheme.colorScheme.error) },
                onClick = {
                  menuExpanded = false
                  showDeleteChatDialog = true
                },
              )
              DropdownMenuItem(
                text = { Text("حساب جدید") },
                onClick = {
                  menuExpanded = false
                  onCreateNewAccount()
                },
              )
            }
          }
        }
      }

      if (state.isLoadingFirstMessage || state.isTranslatingFirstMessage) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = Color(0xFF6366F1))
      }

      // Messages
      LazyColumn(
        state = listState,
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        itemsIndexed(state.chatMessages, key = { _, m -> m.id }) { index, msg ->
          val isLastBot = index == state.chatMessages.lastIndex && msg.role == "bot" && !state.isStreaming
          val showOrig = state.showOriginalMap[msg.id] ?: state.settings.showOriginalDefault
          AiMessageBubble(
            message = msg,
            showOriginal = showOrig,
            isLastBot = isLastBot,
            onCopy = {
              val copyText = if (showOrig && !msg.textRaw.isNullOrBlank()) msg.textRaw else msg.textShown
              clipboard.setText(AnnotatedString(copyText))
              onShowToast("کپی شد")
            },
            onToggleOriginal = { onToggleOriginal(msg.id) },
            onDelete = { pendingDeleteMessage = msg },
            onRetryTranslation = { onRetryTranslation(msg) },
            onRegenerate = onRegenerateLastBot,
          )
        }

        if (state.isStreaming) {
          item(key = "streaming_bubble") {
            AiStreamingBubble(
              text = state.streamingDisplayText,
              isWaitingFirstChunk = state.isWaitingFirstChunk,
            )
          }
        } else if (state.isTranslatingReply) {
          item(key = "translating_bubble") {
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.92f),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color(0xFF6366F1))
                Text("در حال ترجمه پاسخ...", style = MaterialTheme.typography.bodySmall, color = extColors.textSecondary)
              }
            }
          }
        }

        if (!state.chatError.isNullOrBlank()) {
          item(key = "chat_error") {
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.errorContainer,
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = state.chatError,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                  modifier = Modifier.weight(1f),
                )
                if (state.showEmptyReplyRetry) {
                  TextButton(onClick = onRetryEmptyReply, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("تلاش مجدد", fontWeight = FontWeight.Bold)
                  }
                }
              }
            }
          }
        }
      }

      // Composer
      Surface(
        color = extColors.topBarBackground.copy(alpha = 0.97f),
        shadowElevation = 4.dp,
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp),
          verticalAlignment = Alignment.Bottom,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = state.chatInput,
            onValueChange = onInputChange,
            placeholder = { Text("پیام خود را بنویسید...") },
            maxLines = 4,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.weight(1f).testTag("ai_chat_input"),
          )
          if (state.isStreaming) {
            Button(
              onClick = onStopStreaming,
              shape = CircleShape,
              colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
              contentPadding = PaddingValues(0.dp),
              modifier = Modifier.size(48.dp).testTag("ai_chat_stop_button"),
            ) {
              Icon(Icons.Rounded.Stop, contentDescription = "توقف", tint = Color.White)
            }
          } else {
            Button(
              onClick = onSendMessage,
              enabled = state.chatInput.isNotBlank(),
              shape = CircleShape,
              colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1)),
              contentPadding = PaddingValues(0.dp),
              modifier = Modifier.size(48.dp).testTag("ai_chat_send_button"),
            ) {
              Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "ارسال", tint = Color.White)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AiStreamingBubble(text: String, isWaitingFirstChunk: Boolean) {
  val extColors = LocalCardinalColors.current
  Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
    Surface(
      shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 6.dp),
      color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.95f),
      border = BorderStroke(1.dp, Color(0xFF6366F1).copy(alpha = 0.35f)),
      modifier = Modifier.widthIn(max = 310.dp),
    ) {
      Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
        if (isWaitingFirstChunk || text.isBlank()) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color(0xFF6366F1))
            Text("در حال نوشتن...", style = MaterialTheme.typography.bodySmall, color = extColors.textSecondary)
          }
        } else {
          Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = extColors.textPrimary,
            lineHeight = 22.sp,
          )
        }
      }
    }
  }
}

@Composable
private fun AiMessageBubble(
  message: AiMessageEntity,
  showOriginal: Boolean,
  isLastBot: Boolean,
  onCopy: () -> Unit,
  onToggleOriginal: () -> Unit,
  onDelete: () -> Unit,
  onRetryTranslation: () -> Unit,
  onRegenerate: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  val isUser = message.role == "user"
  val hasAlternate = !message.textRaw.isNullOrBlank() && message.textRaw != message.textShown
  val displayedText = if (showOriginal && hasAlternate) message.textRaw.orEmpty() else message.textShown

  Column(
    modifier = Modifier.fillMaxWidth(),
    horizontalAlignment = if (isUser) Alignment.Start else Alignment.End,
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Surface(
      shape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (isUser) 6.dp else 18.dp,
        bottomEnd = if (isUser) 18.dp else 6.dp,
      ),
      color =
        if (isUser) Color(0xFF6366F1)
        else MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.95f),
      border =
        if (isUser) null
        else BorderStroke(1.dp, extColors.cardBorder.copy(alpha = 0.65f)),
      modifier = Modifier.widthIn(max = 320.dp),
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = displayedText,
          style = MaterialTheme.typography.bodyMedium,
          color = if (isUser) Color.White else extColors.textPrimary,
          lineHeight = 22.sp,
        )

        if (message.isIncomplete) {
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color(0xFFF59E0B).copy(alpha = 0.2f),
          ) {
            Text(
              text = "ناقص",
              style = MaterialTheme.typography.labelSmall,
              color = Color(0xFFD97706),
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
          }
        }

        if (message.translationFailed && !isUser) {
          TextButton(
            onClick = onRetryTranslation,
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.size(4.dp))
            Text("تلاش مجدد ترجمه", fontSize = 12.sp)
          }
        }
      }
    }

    // Action row (accessible 48dp touch targets)
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      IconButton(onClick = onCopy) {
        Icon(Icons.Rounded.ContentCopy, contentDescription = "کپی", modifier = Modifier.size(17.dp), tint = extColors.textSecondary)
      }
      if (hasAlternate) {
        IconButton(onClick = onToggleOriginal) {
          Icon(
            Icons.Rounded.Translate,
            contentDescription = if (showOriginal) "نمایش فارسی" else "نمایش متن اصلی",
            modifier = Modifier.size(18.dp),
            tint = if (showOriginal) Color(0xFF6366F1) else extColors.textSecondary,
          )
        }
      }
      IconButton(onClick = onDelete) {
        Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف پیام", modifier = Modifier.size(18.dp), tint = extColors.textSecondary)
      }
    }

    if (isLastBot) {
      OutlinedButton(
        onClick = onRegenerate,
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier.heightIn(min = 48.dp).testTag("ai_regenerate_button"),
      ) {
        Icon(Icons.Rounded.Autorenew, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.size(6.dp))
        Text("پاسخ دیگر", fontSize = 13.sp, fontWeight = FontWeight.Medium)
      }
    }
  }
}
