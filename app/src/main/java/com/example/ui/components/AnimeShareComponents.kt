package com.example.ui.components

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.anime.AnimeShareCodec
import com.example.data.anime.AnimeSiteHelpers
import com.example.data.anime.SharedAnimeCard
import com.example.data.model.ChatDto
import com.example.data.model.SendMessageRequest
import com.example.data.remote.ApiResult
import com.example.data.repository.CardinalRepository
import com.example.ui.theme.LocalCardinalColors
import com.example.ui.theme.PremiumRedEnd
import com.example.ui.theme.PremiumRedMid
import com.example.ui.theme.PremiumRedStart
import com.example.util.Formatters
import com.example.util.isSavedChat
import com.example.util.isSupportBotChat
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

/**
 * Searchable chat picker bottom sheet for sharing an anime card as a rich
 * CARDINAL_ANIME_CARD_V1 text message inside Cardinal Messenger.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AnimeSharePickerSheet(
  card: SharedAnimeCard,
  repo: CardinalRepository,
  initialChats: List<ChatDto> = emptyList(),
  onEnrichCard: (suspend (SharedAnimeCard) -> SharedAnimeCard)? = null,
  onSent: (chatTitle: String) -> Unit,
  onError: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  val scope = rememberCoroutineScope()
  var chats by remember { mutableStateOf(initialChats) }
  var isLoadingChats by remember { mutableStateOf(initialChats.isEmpty()) }
  var sendingChatId by remember { mutableLongStateOf(-1L) }
  var query by remember { mutableStateOf("") }
  var resolvedCard by remember(card.url) { mutableStateOf(card) }
  var isEnriching by remember(card.url) {
    mutableStateOf(onEnrichCard != null && (card.description.trim().length < 20 || card.genres.isEmpty()))
  }
  var enrichDeferred by remember(card.url) { mutableStateOf<Deferred<SharedAnimeCard>?>(null) }

  LaunchedEffect(card.url, onEnrichCard) {
    if (onEnrichCard == null || (card.description.trim().length >= 20 && card.genres.isNotEmpty())) {
      isEnriching = false
      return@LaunchedEffect
    }
    isEnriching = true
    val deferred = async {
      runCatching { onEnrichCard(card) }.getOrDefault(card)
    }
    enrichDeferred = deferred
    val enriched = deferred.await()
    resolvedCard = enriched
    isEnriching = false
  }

  LaunchedEffect(Unit) {
    when (val res = repo.refreshChats()) {
      is ApiResult.Success -> {
        chats = res.data.chats
        isLoadingChats = false
      }
      is ApiResult.Error -> {
        isLoadingChats = false
        if (chats.isEmpty()) {
          onError(res.message)
        }
      }
    }
  }

  val filteredChats = remember(chats, query) {
    val eligible = chats.filter { c ->
      when {
        c.isSupportBotChat() -> false
        c.isBanned -> false
        c.type == "channel" && !c.canPost -> false
        c.type == "private" && (c.isBlockedByMe || c.hasBlockedMe) -> false
        c.type == "group" &&
          c.myRole != "owner" &&
          c.myRole != "admin" &&
          c.memberPermissions?.canSendMessages == false -> false
        else -> true
      }
    }
    val sorted = eligible.sortedWith(
      compareByDescending<ChatDto> { it.isSavedChat() }
        .thenByDescending { it.isPinned }
    ).distinctBy { it.id }

    val q = query.trim().lowercase()
    if (q.isEmpty()) sorted
    else sorted.filter { c ->
      val title = Formatters.chatDisplayTitle(c).lowercase()
      val uname = (c.channelUsername ?: c.peer?.username).orEmpty().lowercase()
      title.contains(q) || uname.contains(q)
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = extColors.topBarBackground,
    dragHandle = { BottomSheetDefaults.DragHandle() },
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(bottom = 18.dp),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "اشتراک‌گذاری در چت",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.ExtraBold,
          color = extColors.textPrimary,
        )
        TextButton(
          onClick = onDismiss,
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text("بستن", color = extColors.textSecondary)
        }
      }

      // Compact preview of the anime being shared
      Surface(
        color = extColors.groupedBackground,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(0.75.dp, PremiumRedMid.copy(alpha = 0.25f)),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 6.dp),
      ) {
        Row(
          modifier = Modifier.padding(10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          val cardOrigin = remember(resolvedCard.url) {
            runCatching {
              val uri = java.net.URI(resolvedCard.url.trim())
              if (!uri.scheme.isNullOrBlank() && !uri.host.isNullOrBlank()) "${uri.scheme}://${uri.host}" else ""
            }.getOrDefault("")
          }
          AnimePosterImage(
            url = resolvedCard.poster,
            siteBaseUrl = cardOrigin,
            contentDescription = resolvedCard.title,
            contentScale = ContentScale.Crop,
            widthPx = 160,
            heightPx = 240,
            modifier = Modifier
              .width(42.dp)
              .height(60.dp)
              .clip(RoundedCornerShape(8.dp)),
          )
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = resolvedCard.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = extColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
              )
              if (isEnriching) {
                CircularProgressIndicator(
                  color = PremiumRedMid,
                  strokeWidth = 1.8.dp,
                  modifier = Modifier.size(12.dp),
                )
              }
            }
            val validRating = AnimeSiteHelpers.cleanValidRating(resolvedCard.rating)
            val meta = listOfNotNull(
              resolvedCard.year.takeIf { it.isNotBlank() },
              validRating.takeIf { it.isNotBlank() }?.let { "★ $it" },
            ).joinToString(" • ")
            if (meta.isNotBlank()) {
              Text(
                text = meta,
                fontSize = 11.sp,
                color = extColors.textSecondary,
                maxLines = 1,
              )
            }
            if (resolvedCard.genres.isNotEmpty()) {
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                resolvedCard.genres.take(4).forEach { g ->
                  Surface(
                    color = PremiumRedMid.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(5.dp),
                  ) {
                    Text(
                      text = g,
                      fontSize = 9.sp,
                      color = PremiumRedStart,
                      maxLines = 1,
                      modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                  }
                }
              }
            }
            if (resolvedCard.description.isNotBlank()) {
              Text(
                text = resolvedCard.description,
                fontSize = 10.sp,
                color = extColors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 14.sp,
              )
            }
          }
        }
      }

      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        singleLine = true,
        placeholder = { Text("جست‌وجوی مخاطب، گروه یا کانال…", fontSize = 13.sp) },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = extColors.textSecondary) },
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
          focusedContainerColor = extColors.groupedBackground,
          unfocusedContainerColor = extColors.groupedBackground,
          focusedBorderColor = PremiumRedMid,
          unfocusedBorderColor = extColors.divider,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 6.dp)
          .testTag("anime_share_search_input"),
      )

      when {
        isLoadingChats -> {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(200.dp),
            contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator(color = PremiumRedMid, strokeWidth = 2.5.dp)
          }
        }

        filteredChats.isEmpty() -> {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 36.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "گفت‌وگویی برای ارسال یافت نشد.",
              style = MaterialTheme.typography.bodyMedium,
              color = extColors.textSecondary,
            )
          }
        }

        else -> {
          LazyColumn(
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f, fill = false)
              .heightIn(max = 380.dp),
            contentPadding = PaddingValues(vertical = 4.dp),
          ) {
            items(filteredChats, key = { it.id }) { targetChat ->
              val title = Formatters.chatDisplayTitle(targetChat)
              val isSaved = targetChat.isSavedChat()
              val isSendingThis = sendingChatId == targetChat.id
              val subtitle = when {
                isSaved -> "فضای ذخیره شخصی شما"
                targetChat.type == "channel" -> "کانال"
                targetChat.type == "group" -> "گروه"
                else -> targetChat.peer?.username?.let { "@$it" }.orEmpty()
              }

              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable(enabled = sendingChatId < 0L) {
                    sendingChatId = targetChat.id
                    scope.launch {
                      val finalCard = runCatching {
                        enrichDeferred?.takeIf { it.isActive }?.await() ?: resolvedCard
                      }.getOrDefault(resolvedCard)
                      val payload = AnimeShareCodec.encode(finalCard)
                      when (
                        val res = repo.sendMessage(
                          targetChat.id,
                          SendMessageRequest(messageType = "text", body = payload),
                        )
                      ) {
                        is ApiResult.Success -> {
                          sendingChatId = -1L
                          onSent(title)
                          onDismiss()
                        }
                        is ApiResult.Error -> {
                          sendingChatId = -1L
                          onError(res.message)
                        }
                      }
                    }
                  }
                  .padding(horizontal = 16.dp, vertical = 10.dp)
                  .heightIn(min = 52.dp)
                  .testTag("anime_share_chat_${targetChat.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                CardinalAvatar(
                  title = title,
                  avatarUrl = targetChat.avatarUrl ?: targetChat.peer?.avatarUrl,
                  avatarColor = targetChat.avatarColor ?: targetChat.peer?.avatarColor,
                  avatarIsHeavy = targetChat.avatarIsHeavy || (targetChat.peer?.avatarIsHeavy == true),
                  isSavedMessages = isSaved,
                  size = 44.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = extColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  if (subtitle.isNotBlank()) {
                    Text(
                      text = subtitle,
                      fontSize = 11.sp,
                      color = extColors.textSecondary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
                if (isSendingThis) {
                  CircularProgressIndicator(
                    color = PremiumRedMid,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp),
                  )
                } else {
                  Icon(
                    imageVector = Icons.Rounded.Send,
                    contentDescription = "ارسال به $title",
                    tint = PremiumRedStart,
                    modifier = Modifier.size(20.dp),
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

/**
 * Rich shared Anime card rendered inside MessageBubbleItem.
 * SECURITY: Never displays source site name or source URL anywhere on the card.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SharedAnimeMessageCard(
  card: SharedAnimeCard,
  hasRedBadge: Boolean,
  textColor: Color,
  metaColor: Color,
  isMine: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val validRating = remember(card.rating) { AnimeSiteHelpers.cleanValidRating(card.rating) }
  val cardBg = if (isMine) Color(0x33000000) else Color(0x16000000)
  val borderColor = if (isMine) Color.White.copy(alpha = 0.22f) else PremiumRedMid.copy(alpha = 0.28f)

  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(14.dp),
    color = cardBg,
    border = BorderStroke(1.dp, borderColor),
    modifier = modifier
      .widthIn(min = 228.dp, max = 290.dp)
      .testTag("shared_anime_message_card"),
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
      ) {
        Box(
          modifier = Modifier
            .width(74.dp)
            .height(108.dp)
            .clip(RoundedCornerShape(10.dp)),
        ) {
          val cardOrigin = remember(card.url) {
            runCatching {
              val uri = java.net.URI(card.url.trim())
              if (!uri.scheme.isNullOrBlank() && !uri.host.isNullOrBlank()) "${uri.scheme}://${uri.host}" else ""
            }.getOrDefault("")
          }
          AnimePosterImage(
            url = card.poster,
            siteBaseUrl = cardOrigin,
            contentDescription = card.title,
            contentScale = ContentScale.Crop,
            widthPx = 240,
            heightPx = 360,
            modifier = Modifier.fillMaxSize(),
          )
          if (validRating.isNotBlank()) {
            Surface(
              color = Color(0xCC000000),
              shape = RoundedCornerShape(5.dp),
              modifier = Modifier
                .align(Alignment.TopStart)
                .padding(4.dp),
            ) {
              Text(
                text = "★ $validRating",
                color = Color(0xFFFCD34D),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
              )
            }
          }
        }

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Surface(
            color = PremiumRedMid.copy(alpha = 0.88f),
            shape = RoundedCornerShape(6.dp),
          ) {
            Text(
              text = "🎬 انیمه پیشنهادی",
              color = Color.White,
              fontSize = 9.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
          Text(
            text = card.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold,
            color = textColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 18.sp,
          )
          if (card.year.isNotBlank() || card.genres.isNotEmpty()) {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(4.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              if (card.year.isNotBlank()) {
                Surface(
                  color = Color.White.copy(alpha = 0.14f),
                  shape = RoundedCornerShape(5.dp),
                ) {
                  Text(
                    text = card.year,
                    fontSize = 10.sp,
                    color = metaColor,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                  )
                }
              }
              card.genres.take(4).forEach { g ->
                Surface(
                  color = PremiumRedMid.copy(alpha = 0.18f),
                  shape = RoundedCornerShape(5.dp),
                ) {
                  Text(
                    text = g,
                    fontSize = 10.sp,
                    color = if (isMine) Color(0xFFFFE4E6) else PremiumRedStart,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                  )
                }
              }
            }
          }
          if (card.description.isNotBlank()) {
            Text(
              text = card.description,
              fontSize = 11.sp,
              color = metaColor,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              lineHeight = 15.sp,
            )
          }
        }
      }

      // Bottom CTA button
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 38.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(
            Brush.horizontalGradient(
              if (hasRedBadge) listOf(PremiumRedStart, PremiumRedEnd)
              else listOf(Color(0xFF334155), Color(0xFF1E293B))
            )
          )
          .padding(horizontal = 10.dp, vertical = 7.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Icon(
            imageVector = if (hasRedBadge) Icons.Rounded.PlayArrow else Icons.Rounded.Visibility,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = if (hasRedBadge) "مشاهده جزئیات، پخش و دانلود" else "مشاهده اطلاعات انیمه",
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

/**
 * STRICT read-only preview dialog for users WITHOUT an active Red Badge.
 * Displays ONLY poster, title, valid rating, year, genres, and synopsis.
 * Zero download links, zero streaming links, zero source site name/URL,
 * zero bookmark button, zero extraction requests.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LockedSharedAnimePreviewDialog(
  card: SharedAnimeCard,
  onDismiss: () -> Unit,
) {
  val extColors = LocalCardinalColors.current
  val validRating = remember(card.rating) { AnimeSiteHelpers.cleanValidRating(card.rating) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(22.dp),
      color = extColors.topBarBackground,
      border = BorderStroke(1.dp, PremiumRedMid.copy(alpha = 0.28f)),
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 28.dp)
        .widthIn(max = 420.dp)
        .testTag("locked_shared_anime_dialog"),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
      ) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(210.dp),
        ) {
          val cardOrigin = remember(card.url) {
            runCatching {
              val uri = java.net.URI(card.url.trim())
              if (!uri.scheme.isNullOrBlank() && !uri.host.isNullOrBlank()) "${uri.scheme}://${uri.host}" else ""
            }.getOrDefault("")
          }
          AnimePosterImage(
            url = card.poster,
            siteBaseUrl = cardOrigin,
            contentDescription = card.title,
            contentScale = ContentScale.Crop,
            widthPx = 480,
            heightPx = 320,
            modifier = Modifier.fillMaxSize(),
          )
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(
                Brush.verticalGradient(
                  listOf(Color(0x44000000), Color(0xBB0B0E17), extColors.topBarBackground)
                )
              ),
          )
          IconButton(
            onClick = onDismiss,
            modifier = Modifier
              .align(Alignment.TopEnd)
              .padding(6.dp)
              .size(48.dp)
              .clip(CircleShape)
              .background(Color(0x88000000)),
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = "بستن",
              tint = Color.White,
            )
          }
          if (validRating.isNotBlank()) {
            Surface(
              color = Color(0xCC000000),
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp),
            ) {
              Text(
                text = "★ $validRating",
                color = Color(0xFFFCD34D),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          }
        }

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = card.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = extColors.textPrimary,
          )

          if (card.year.isNotBlank() || card.genres.isNotEmpty()) {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              if (card.year.isNotBlank()) {
                Surface(
                  color = extColors.groupedBackground,
                  shape = RoundedCornerShape(999.dp),
                  border = BorderStroke(0.5.dp, extColors.divider),
                ) {
                  Text(
                    text = card.year,
                    fontSize = 11.sp,
                    color = extColors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                  )
                }
              }
              card.genres.take(6).forEach { g ->
                Surface(
                  color = PremiumRedMid.copy(alpha = 0.14f),
                  shape = RoundedCornerShape(999.dp),
                ) {
                  Text(
                    text = g,
                    fontSize = 11.sp,
                    color = PremiumRedStart,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                  )
                }
              }
            }
          }

          if (card.description.isNotBlank()) {
            Text(
              text = card.description,
              style = MaterialTheme.typography.bodySmall,
              color = extColors.textSecondary,
              lineHeight = 20.sp,
            )
          }

          Spacer(Modifier.height(4.dp))

          // Strict Red Badge Lock Banner
          Surface(
            color = PremiumRedMid.copy(alpha = 0.11f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, PremiumRedMid.copy(alpha = 0.36f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Lock,
                  contentDescription = null,
                  tint = PremiumRedStart,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = "محتوای ویژه تیک قرمز",
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 13.sp,
                  color = PremiumRedStart,
                )
              }
              Text(
                text = "لینک‌های دانلود، پخش آنلاین و ذخیره‌سازی ویژه اعضای دارای تیک قرمز است.",
                style = MaterialTheme.typography.bodySmall,
                color = extColors.textPrimary,
                textAlign = TextAlign.Center,
                lineHeight = 19.sp,
              )
              Text(
                text = "برای تهیه اشتراک به پشتیبانی @support پیام دهید.",
                fontSize = 11.sp,
                color = extColors.textSecondary,
                textAlign = TextAlign.Center,
              )
            }
          }

          Button(
            onClick = onDismiss,
            colors = ButtonDefaults.buttonColors(containerColor = PremiumRedMid),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("locked_shared_anime_close_button"),
          ) {
            Text("متوجه شدم", color = Color.White, fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}
