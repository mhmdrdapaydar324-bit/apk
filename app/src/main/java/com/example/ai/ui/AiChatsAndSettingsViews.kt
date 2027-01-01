package com.example.ai.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.data.local.AiChatListItem
import com.example.ai.data.local.AiLangMode
import com.example.ui.components.CardinalAlertDialog
import com.example.ui.theme.LocalCardinalColors

@Composable
internal fun AiChatsListView(
  chats: List<AiChatListItem>,
  onBack: () -> Unit,
  onOpenChat: (String) -> Unit,
  onDeleteChat: (String) -> Unit,
  onGoToDiscover: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  var pendingDeleteId by remember { mutableStateOf<String?>(null) }

  pendingDeleteId?.let { targetId ->
    CardinalAlertDialog(
      onDismissRequest = { pendingDeleteId = null },
      title = { Text("حذف گفتگو") },
      text = { Text("این گفتگو حذف می‌شود، اما شخصیت ذخیره‌شده و اطلاعات آن باقی می‌ماند.") },
      confirmButton = {
        TextButton(
          onClick = {
            pendingDeleteId = null
            onDeleteChat(targetId)
          },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text("حذف", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeleteId = null }, modifier = Modifier.heightIn(min = 48.dp)) {
          Text("انصراف")
        }
      },
    )
  }

  Box(modifier = Modifier.fillMaxSize().background(extColors.listBackground)) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 720.dp)
        .align(Alignment.TopCenter),
    ) {
      Surface(color = extColors.topBarBackground, shadowElevation = 1.dp) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(onClick = onBack, modifier = Modifier.testTag("ai_chats_back_button")) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "بازگشت", tint = extColors.textPrimary)
          }
          Text(
            text = "گفتگوهای هوشیار",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = extColors.textPrimary,
          )
        }
      }

      if (chats.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(
              text = "هنوز هیچ گفتگویی شروع نکرده‌اید.",
              style = MaterialTheme.typography.bodyMedium,
              color = extColors.textSecondary,
            )
            Button(
              onClick = onGoToDiscover,
              shape = RoundedCornerShape(14.dp),
              colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1)),
              modifier = Modifier.heightIn(min = 48.dp).testTag("ai_chats_empty_discover_button"),
            ) {
              Text("کشف شخصیت‌ها", fontWeight = FontWeight.Bold)
            }
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(chats, key = { it.chat.id }) { item ->
            val name = item.character?.sceneName ?: item.chat.id
            val preview = item.chat.lastMessagePreview?.take(60)?.takeIf { it.isNotBlank() }
              ?: "برای ادامه گفتگو لمس کنید"
            Surface(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .clickable { onOpenChat(item.chat.id) }
                .testTag("ai_chat_list_item_${item.chat.id}"),
              shape = RoundedCornerShape(18.dp),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              border = BorderStroke(1.dp, extColors.cardBorder.copy(alpha = 0.65f)),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                AiCharacterAvatar(
                  name = name,
                  imageUrl = item.character?.avatarUrl ?: item.character?.coverUrl,
                  size = 54.dp,
                  cornerRadius = 15.dp,
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = extColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = preview,
                    style = MaterialTheme.typography.bodySmall,
                    color = extColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                IconButton(
                  onClick = { pendingDeleteId = item.chat.id },
                  modifier = Modifier.testTag("ai_chat_delete_${item.chat.id}"),
                ) {
                  Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف گفتگو", tint = extColors.textSecondary)
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun AiSettingsView(
  state: HushyarUiState,
  onBack: () -> Unit,
  onTranslateToggle: (Boolean) -> Unit,
  onLangModeSelect: (AiLangMode) -> Unit,
  onShowOriginalDefaultToggle: (Boolean) -> Unit,
  onOpenSaved: () -> Unit,
  onExportAllChats: () -> Unit,
  onClearAllChats: () -> Unit,
  onCreateNewAccount: () -> Unit,
  onLogout: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  var showClearDialog by remember { mutableStateOf(false) }

  if (showClearDialog) {
    CardinalAlertDialog(
      onDismissRequest = { showClearDialog = false },
      title = { Text("پاک کردن همه گفتگوها") },
      text = { Text("تمام پیام‌ها و گفتگوها پاک می‌شوند، اما شخصیت‌ها و ذخیره‌شده‌ها دست‌نخورده باقی می‌مانند.") },
      confirmButton = {
        TextButton(
          onClick = {
            showClearDialog = false
            onClearAllChats()
          },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text("پاک کردن", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showClearDialog = false }, modifier = Modifier.heightIn(min = 48.dp)) {
          Text("انصراف")
        }
      },
    )
  }

  Box(modifier = Modifier.fillMaxSize().background(extColors.listBackground)) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 680.dp)
        .align(Alignment.TopCenter),
    ) {
      Surface(color = extColors.topBarBackground, shadowElevation = 1.dp) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(onClick = onBack, modifier = Modifier.testTag("ai_settings_back_button")) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "بازگشت", tint = extColors.textPrimary)
          }
          Text(
            text = "تنظیمات هوشیار",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = extColors.textPrimary,
          )
        }
      }

      Column(
        modifier = Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Translation settings
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(18.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(1.dp, extColors.cardBorder.copy(alpha = 0.65f)),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("ترجمه خودکار", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = extColors.textPrimary)
                Text("ترجمه رفت‌وبرگشت پیام‌ها و معرفی شخصیت‌ها", style = MaterialTheme.typography.labelSmall, color = extColors.textSecondary)
              }
              Switch(
                checked = state.settings.translateEnabled,
                onCheckedChange = onTranslateToggle,
                modifier = Modifier.testTag("ai_setting_translate_switch"),
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("نمایش متن اصلی به‌صورت پیش‌فرض", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = extColors.textPrimary)
                Text("در حباب‌های چت ابتدا نسخه اصلی نشان داده شود", style = MaterialTheme.typography.labelSmall, color = extColors.textSecondary)
              }
              Switch(
                checked = state.settings.showOriginalDefault,
                onCheckedChange = onShowOriginalDefaultToggle,
                modifier = Modifier.testTag("ai_setting_show_orig_switch"),
              )
            }
          }
        }

        // Language Mode 3-way selector
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(18.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(1.dp, extColors.cardBorder.copy(alpha = 0.65f)),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = "حالت زبان ارسال پیام",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              color = extColors.textPrimary,
            )
            AiLangMode.entries.forEach { mode ->
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .clickable { onLangModeSelect(mode) }
                  .padding(vertical = 6.dp)
                  .heightIn(min = 48.dp)
                  .testTag("ai_lang_mode_${mode.name.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                RadioButton(
                  selected = state.settings.langMode == mode,
                  onClick = { onLangModeSelect(mode) },
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(mode.labelFa, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = extColors.textPrimary)
                  Text(mode.subtitleFa, style = MaterialTheme.typography.labelSmall, color = extColors.textSecondary, lineHeight = 16.sp)
                }
              }
            }
          }
        }

        // Data & Shortcuts
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(18.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(1.dp, extColors.cardBorder.copy(alpha = 0.65f)),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = onOpenSaved,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai_settings_saved_button"),
            ) {
              Icon(Icons.Rounded.Star, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.size(8.dp))
              Text("ذخیره‌شده‌ها")
            }
            OutlinedButton(
              onClick = onExportAllChats,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai_settings_export_all_button"),
            ) {
              Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.size(8.dp))
              Text("خروجی همه گفتگوها (.txt)")
            }
            OutlinedButton(
              onClick = { showClearDialog = true },
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai_settings_clear_chats_button"),
            ) {
              Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.size(8.dp))
              Text("پاک کردن همه گفتگوها", color = MaterialTheme.colorScheme.error)
            }
          }
        }

        // Account Actions
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(18.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(1.dp, extColors.cardBorder.copy(alpha = 0.65f)),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
              onClick = onCreateNewAccount,
              shape = RoundedCornerShape(12.dp),
              colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1), contentColor = Color.White),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai_settings_new_account_button"),
            ) {
              Icon(Icons.Rounded.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.size(8.dp))
              Text("ساخت حساب جدید (با حفظ تاریخچه)", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
              onClick = onLogout,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai_settings_logout_button"),
            ) {
              Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.size(8.dp))
              Text("خروج از حساب هوش مصنوعی")
            }
          }
        }
      }
    }
  }
}
