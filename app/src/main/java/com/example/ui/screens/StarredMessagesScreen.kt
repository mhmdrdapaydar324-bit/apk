package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.MessageDto
import com.example.data.remote.ApiResult
import com.example.data.repository.CardinalRepository
import com.example.ui.components.VipGateCard
import com.example.util.Formatters
import com.example.util.GlassButtonParser
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StarredMessagesScreen(
  repo: CardinalRepository,
  hasVipAccess: Boolean,
  onBack: () -> Unit,
  onOpenMessage: (chatId: Long, messageId: Long) -> Unit,
) {
  val scope = rememberCoroutineScope()
  var isLoading by remember { mutableStateOf(hasVipAccess) }
  var messages by remember { mutableStateOf<List<MessageDto>>(emptyList()) }
  var errorText by remember { mutableStateOf<String?>(null) }
  var serverLocked by remember { mutableStateOf(false) }

  LaunchedEffect(hasVipAccess) {
    if (!hasVipAccess) {
      isLoading = false
      return@LaunchedEffect
    }
    isLoading = true
    when (val res = repo.getStarredMessages()) {
      is ApiResult.Success -> {
        messages = res.data.allMessages.distinctBy { it.id }
        errorText = null
      }
      is ApiResult.Error -> {
        if (res.errorCode == "VIP_OR_OFFICIAL_REQUIRED") {
          serverLocked = true
        } else {
          errorText = res.message
        }
      }
    }
    isLoading = false
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("★ پیام‌های نشان‌شده", fontWeight = FontWeight.Bold) },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "بازگشت")
          }
        },
      )
    }
  ) { padding ->
    Box(modifier = Modifier.fillMaxSize().padding(padding)) {
      when {
        !hasVipAccess || serverLocked -> {
          VipGateCard(
            title = "پیام‌های نشان‌شده (★)",
            description = "امکان ذخیره و مرور پیام‌های نشان‌شده فقط برای دارندگان تیک طلایی ویژه (VIP) یا تیک آبی رسمی کاردینال فعال است.",
            modifier = Modifier.align(Alignment.Center),
          )
        }
        isLoading -> {
          CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        }
        errorText != null -> {
          Text(
            text = errorText.orEmpty(),
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.align(Alignment.Center).padding(20.dp),
          )
        }
        messages.isEmpty() -> {
          Text(
            text = "هنوز پیامی را نشان‌دار نکرده‌اید.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.Center),
          )
        }
        else -> {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            items(
              items = messages,
              key = { it.id },
              contentType = { "starred_msg" },
            ) { msg ->
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth().clickable { onOpenMessage(msg.chatId, msg.id) },
              ) {
                Row(
                  modifier = Modifier.padding(14.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                      text = msg.chatTitle ?: msg.sender?.fullName ?: "گفت‌وگو",
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.primary,
                      fontWeight = FontWeight.SemiBold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    val previewText =
                      remember(msg.id, msg.body, msg.media?.filename, msg.poll?.question) {
                        msg.body?.ifBlank { null }?.let { GlassButtonParser.formatPreview(it) }
                          ?: msg.media?.filename
                          ?: msg.poll?.question
                          ?: "پیام"
                      }
                    val formattedTime =
                      remember(msg.id, msg.createdAt) {
                        Formatters.formatShortDateTime(msg.createdAt)
                      }
                    Text(
                      text = previewText,
                      style = MaterialTheme.typography.bodyMedium,
                      maxLines = 3,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = formattedTime,
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  IconButton(
                    onClick = {
                      scope.launch {
                        val res = repo.toggleStarMessage(msg.id, starred = false)
                        if (res is ApiResult.Success) {
                          messages = messages.filterNot { it.id == msg.id }
                        }
                      }
                    },
                  ) {
                    Icon(
                      imageVector = Icons.Default.Star,
                      contentDescription = "برداشتن ستاره",
                      tint = Color(0xFFF5C451),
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
