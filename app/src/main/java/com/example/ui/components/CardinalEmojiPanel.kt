package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.repeatCount
import coil.size.Precision
import com.example.CardinalApplication
import com.example.data.media.GifItem
import com.example.ui.theme.LocalCardinalColors
import java.text.BreakIterator
import java.util.Locale
import kotlinx.coroutines.delay

private enum class EmojiPanelMode {
  EMOJI,
  GIF,
}

private data class EmojiCategory(
  val id: String,
  val icon: String,
  val label: String,
  val emojis: List<String>,
)

private data class GifCategoryFilter(
  val id: String,
  val label: String,
)

private val GIF_CATEGORIES = listOf(
  GifCategoryFilter("all", "همه"),
  GifCategoryFilter("saved", "⭐ ذخیره‌شده"),
  GifCategoryFilter("laugh", "😂 خنده"),
  GifCategoryFilter("love", "❤️ عشق"),
  GifCategoryFilter("ok", "👍 تایید"),
  GifCategoryFilter("react", "😮 واکنش"),
  GifCategoryFilter("cute", "🐱 بامزه"),
)

private val EMOJI_CATEGORIES = listOf(
  EmojiCategory(
    id = "recent",
    icon = "🕒",
    label = "اخیر",
    emojis = emptyList(),
  ),
  EmojiCategory(
    id = "smileys",
    icon = "😀",
    label = "صورتک‌ها",
    emojis = listOf(
      "😀", "😃", "😄", "😁", "😆", "😅", "🤣", "😂",
      "🙂", "🙃", "🫠", "😉", "😊", "😇", "🥰", "😍",
      "🤩", "😘", "😗", "☺️", "😚", "😙", "🥲", "😋",
      "😛", "😜", "🤪", "😝", "🤑", "🤗", "🤭", "🫢",
      "🫣", "🤫", "🤔", "🫡", "🤐", "🤨", "😐", "😑",
      "😶", "🫥", "😏", "😒", "🙄", "😬", "😮‍💨", "🤥",
      "😌", "😔", "😪", "🤤", "😴", "😷", "🤒", "🤕",
      "🤢", "🤮", "🤧", "🥵", "🥶", "🥴", "😵", "😵‍💫",
      "🤯", "🤠", "🥳", "🥸", "😎", "🤓", "🧐", "😕",
      "🫤", "😟", "🙁", "☹️", "😮", "😯", "😲", "😳",
      "🥺", "🥹", "😦", "😧", "😨", "😰", "😥", "😢",
      "😭", "😱", "😖", "😣", "😞", "😓", "😩", "😫",
      "🥱", "😤", "😡", "😠", "🤬", "😈", "👿", "💀",
    ),
  ),
  EmojiCategory(
    id = "people",
    icon = "👋",
    label = "دست‌ها و افراد",
    emojis = listOf(
      "👋", "🤚", "🖐️", "✋", "🖖", "🫱", "🫲", "👌",
      "🤌", "🤏", "✌️", "🤞", "🫰", "🤟", "🤘", "🤙",
      "👈", "👉", "👆", "🖕", "👇", "☝️", "🫵", "👍",
      "👎", "✊", "👊", "🤛", "🤜", "👏", "🙌", "🫶",
      "👐", "🤲", "🤝", "🙏", "✍️", "💅", "🤳", "💪",
      "👀", "👁️", "👅", "👄", "💋", "👶", "🧒", "👦",
      "👧", "🧑", "👨", "👩", "🧓", "👴", "👵", "🫡",
    ),
  ),
  EmojiCategory(
    id = "hearts",
    icon = "❤️",
    label = "قلب و احساسات",
    emojis = listOf(
      "❤️", "🩷", "🧡", "💛", "💚", "💙", "🩵", "💜",
      "🤎", "🖤", "🩶", "🤍", "💔", "❤️‍🔥", "❤️‍🩹", "❣️",
      "💕", "💞", "💓", "💗", "💖", "💘", "💝", "💟",
      "✨", "🌟", "⭐", "💫", "🔥", "💥", "💯", "👑",
      "💎", "🎉", "🎊", "🎈", "🎁", "🏆", "🥇", "🌈",
      "☀️", "🌙", "🌹", "🥀", "💐", "🫶", "💌", "🔔",
    ),
  ),
  EmojiCategory(
    id = "nature",
    icon = "🐱",
    label = "حیوانات و طبیعت",
    emojis = listOf(
      "🐱", "🐶", "🐭", "🐹", "🐰", "🦊", "🐻", "🐼",
      "🐻‍❄️", "🐨", "🐯", "🦁", "🐮", "🐷", "🐸", "🐵",
      "🙈", "🙉", "🙊", "🐔", "🐧", "🐦", "🦅", "🦉",
      "🦇", "🐺", "🐴", "🦄", "🐝", "🦋", "🐌", "🐢",
      "🐍", "🐬", "🐳", "🦈", "🐙", "🌸", "🌺", "🌻",
      "🌷", "🌱", "🌲", "🌳", "🌴", "🍀", "🍁", "🍂",
    ),
  ),
  EmojiCategory(
    id = "food",
    icon = "🍕",
    label = "خوراکی و نوشیدنی",
    emojis = listOf(
      "🍕", "🍔", "🍟", "🌭", "🥪", "🌮", "🌯", "🥙",
      "🍳", "🍲", "🥗", "🍿", "🧂", "🍚", "🍛", "🍜",
      "🍝", "🍣", "🍤", "🍦", "🍧", "🍨", "🍩", "🍪",
      "🎂", "🍰", "🧁", "🍫", "🍬", "🍭", "🍎", "🍐",
      "🍊", "🍋", "🍌", "🍉", "🍇", "🍓", "🫐", "🍒",
      "🍑", "🥭", "☕", "🍵", "🧃", "🥤", "🧋", "🍯",
    ),
  ),
  EmojiCategory(
    id = "objects",
    icon = "⚽",
    label = "فعالیت و اشیا",
    emojis = listOf(
      "⚽", "🏀", "🏈", "⚾", "🎾", "🏐", "🎱", "🏓",
      "🏸", "🥊", "🎯", "🎮", "🕹️", "🎲", "♟️", "🎧",
      "🎤", "🎸", "🎹", "🥁", "🎬", "🎨", "📷", "📸",
      "💻", "🖥️", "📱", "⌚", "⌨️", "🖱️", "💡", "🔦",
      "📚", "📖", "📝", "✏️", "📌", "📎", "🔒", "🔑",
      "🚀", "✈️", "🚗", "🚕", "🏎️", "🏍️", "⏰", "⏳",
    ),
  ),
  EmojiCategory(
    id = "flags",
    icon = "🇮🇷",
    label = "پرچم‌ها و نمادها",
    emojis = listOf(
      "🇮🇷", "🇺🇸", "🇬🇧", "🇩🇪", "🇫🇷", "🇮🇹", "🇪🇸", "🇹🇷",
      "🇦🇪", "🇶🇦", "🇸🇦", "🇮🇶", "🇷🇺", "🇨🇳", "🇯🇵", "🇰🇷",
      "🇮🇳", "🇨🇦", "🇦🇺", "🇧🇷", "✅", "☑️", "✔️", "❌",
      "❓", "❗", "‼️", "⚠️", "🚫", "♻️", "➕", "➖",
      "➡️", "⬅️", "⬆️", "⬇️", "🔄", "🔴", "🟠", "🟡",
    ),
  ),
)

fun insertEmojiAtCursor(value: TextFieldValue, emoji: String): TextFieldValue {
  val text = value.text
  val start = value.selection.min.coerceIn(0, text.length)
  val end = value.selection.max.coerceIn(0, text.length)
  val updated = buildString(text.length + emoji.length) {
    append(text, 0, start)
    append(emoji)
    append(text, end, text.length)
  }
  val newCursor = (start + emoji.length).coerceIn(0, updated.length)
  return value.copy(text = updated, selection = TextRange(newCursor))
}

fun deleteGraphemeAtCursor(value: TextFieldValue): TextFieldValue {
  val text = value.text
  if (text.isEmpty()) return value
  val selMin = value.selection.min.coerceIn(0, text.length)
  val selMax = value.selection.max.coerceIn(0, text.length)
  if (selMin != selMax) {
    val updated = text.removeRange(selMin, selMax)
    return value.copy(text = updated, selection = TextRange(selMin))
  }
  if (selMin == 0) return value
  val iterator = BreakIterator.getCharacterInstance()
  iterator.setText(text)
  val prevBoundary = iterator.preceding(selMin)
  val deleteFrom = if (prevBoundary == BreakIterator.DONE) (selMin - 1).coerceAtLeast(0) else prevBoundary
  val updated = text.removeRange(deleteFrom, selMin)
  return value.copy(text = updated, selection = TextRange(deleteFrom))
}

fun insertEmojiIntoState(state: TextFieldState, emoji: String, maxLength: Int = 4096): String? {
  val text = state.text.toString()
  val start = state.selection.min.coerceIn(0, text.length)
  val end = state.selection.max.coerceIn(0, text.length)
  if (text.length - (end - start) + emoji.length > maxLength) return null
  state.edit {
    replace(start, end, emoji)
    selection = TextRange((start + emoji.length).coerceIn(0, length))
  }
  return state.text.toString()
}

fun deleteGraphemeFromState(state: TextFieldState): String {
  val text = state.text.toString()
  if (text.isEmpty()) return ""
  val selMin = state.selection.min.coerceIn(0, text.length)
  val selMax = state.selection.max.coerceIn(0, text.length)
  if (selMin != selMax) {
    state.edit {
      replace(selMin, selMax, "")
      selection = TextRange(selMin)
    }
    return state.text.toString()
  }
  if (selMin == 0) return text
  val iterator = BreakIterator.getCharacterInstance()
  iterator.setText(text)
  val prevBoundary = iterator.preceding(selMin)
  val deleteFrom = if (prevBoundary == BreakIterator.DONE) (selMin - 1).coerceAtLeast(0) else prevBoundary
  state.edit {
    replace(deleteFrom, selMin, "")
    selection = TextRange(deleteFrom)
  }
  return state.text.toString()
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CardinalEmojiPanel(
  recentEmojis: List<String>,
  height: Dp,
  onEmojiSelected: (String) -> Unit,
  onBackspace: () -> Unit,
  onGifSelected: (GifItem) -> Unit = {},
  onPickLocalGif: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val extColors = LocalCardinalColors.current
  val context = LocalContext.current
  val app = remember(context) { context.applicationContext as CardinalApplication }
  val gifRepo = app.gifRepository
  val savedGifs by gifRepo.savedGifsFlow.collectAsStateWithLifecycle()

  var panelMode by remember { mutableStateOf(EmojiPanelMode.EMOJI) }
  var selectedCategoryId by remember {
    mutableStateOf(if (recentEmojis.size >= 8) "recent" else "smileys")
  }
  var gifCategory by remember { mutableStateOf("all") }
  var gifSearchQuery by remember { mutableStateOf("") }
  var onlineResults by remember { mutableStateOf<List<GifItem>>(emptyList()) }
  var gifPendingDelete by remember { mutableStateOf<GifItem?>(null) }

  LaunchedEffect(panelMode, gifSearchQuery) {
    if (panelMode != EmojiPanelMode.GIF) return@LaunchedEffect
    val q = gifSearchQuery.trim()
    if (q.length < 2) {
      onlineResults = emptyList()
      return@LaunchedEffect
    }
    delay(350L)
    onlineResults = gifRepo.searchOnlineGifs(q)
  }

  val activeCategory = remember(selectedCategoryId) {
    EMOJI_CATEGORIES.firstOrNull { it.id == selectedCategoryId } ?: EMOJI_CATEGORIES[1]
  }
  val activeEmojis = remember(activeCategory, recentEmojis) {
    if (activeCategory.id == "recent") recentEmojis else activeCategory.emojis
  }
  val emojiTextStyle = remember {
    androidx.compose.ui.text.TextStyle(
      fontSize = 25.sp,
      textAlign = TextAlign.Center,
    )
  }

  val displayedGifs =
    remember(gifCategory, gifSearchQuery, savedGifs, onlineResults) {
      val q = gifSearchQuery.trim().lowercase(Locale.ROOT)
      val base =
        when (gifCategory) {
          "saved" -> savedGifs
          "all" -> (savedGifs + gifRepo.curatedGifs + onlineResults).distinctBy { it.url }
          else -> gifRepo.curatedGifs.filter { it.category == gifCategory }
        }
      if (q.isEmpty()) {
        base
      } else {
        val localFiltered =
          base.filter { item ->
            item.title.lowercase(Locale.ROOT).contains(q) ||
              item.tags.any { it.lowercase(Locale.ROOT).contains(q) }
          }
        (localFiltered + onlineResults).distinctBy { it.url }
      }
    }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .height(height)
        .background(extColors.topBarBackground)
        .testTag("emoji_pack_panel"),
  ) {
    HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)

    if (panelMode == EmojiPanelMode.EMOJI) {
      // Compact category strip + prominent GIF button + Backspace button
      Row(
        modifier = Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        EMOJI_CATEGORIES.forEach { cat ->
          val isSelected = cat.id == activeCategory.id
          Box(
            modifier =
              Modifier.weight(1f)
                .fillMaxHeight()
                .padding(vertical = 5.dp, horizontal = 1.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isSelected) extColors.accentSoft else Color.Transparent)
                .clickable { selectedCategoryId = cat.id }
                .testTag("emoji_cat_${cat.id}"),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = cat.icon,
              fontSize = 17.sp,
              textAlign = TextAlign.Center,
            )
          }
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = extColors.accentSoft,
          border = BorderStroke(0.8.dp, extColors.accent.copy(alpha = 0.4f)),
          modifier =
            Modifier.padding(horizontal = 3.dp)
              .minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(999.dp))
              .clickable { panelMode = EmojiPanelMode.GIF }
              .testTag("emoji_switch_to_gif_button"),
        ) {
          Text(
            text = "GIF",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = extColors.accentText,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
          )
        }
        IconButton(
          onClick = onBackspace,
          modifier = Modifier.testTag("emoji_backspace_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Outlined.Backspace,
            contentDescription = "پاک کردن",
            tint = extColors.textSecondary,
            modifier = Modifier.size(19.dp),
          )
        }
      }

      HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)

      if (activeEmojis.isEmpty()) {
        Box(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "هنوز ایموجی‌ای استفاده نکرده‌اید",
            style = MaterialTheme.typography.bodySmall,
            color = extColors.textSecondary,
          )
        }
      } else {
        LazyVerticalGrid(
          columns = GridCells.Fixed(8),
          contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
          modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
          items(
            items = activeEmojis.distinct(),
            key = { "${activeCategory.id}_$it" },
            contentType = { "emoji" },
          ) { emoji ->
            Box(
              modifier =
                Modifier.height(44.dp)
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(8.dp))
                  .clickable { onEmojiSelected(emoji) },
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = emoji,
                style = emojiTextStyle,
              )
            }
          }
        }
      }
    } else {
      // GIF Panel Mode
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = extColors.groupedBackground,
            border = BorderStroke(0.6.dp, extColors.cardBorder),
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(999.dp))
                .clickable { panelMode = EmojiPanelMode.EMOJI }
                .testTag("gif_switch_to_emoji_button"),
          ) {
            Text(
              text = "😊 ایموجی",
              fontSize = 11.5.sp,
              fontWeight = FontWeight.SemiBold,
              color = extColors.textPrimary,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
          }

          Surface(
            shape = RoundedCornerShape(999.dp),
            color = extColors.groupedBackground,
            border = BorderStroke(0.6.dp, extColors.cardBorder),
            modifier = Modifier.weight(1f).height(36.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = extColors.textDim,
                modifier = Modifier.size(16.dp),
              )
              Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (gifSearchQuery.isEmpty()) {
                  Text(
                    text = "جست‌وجوی گیف...",
                    fontSize = 12.sp,
                    color = extColors.textDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                BasicTextField(
                  value = gifSearchQuery,
                  onValueChange = { gifSearchQuery = it },
                  singleLine = true,
                  textStyle = MaterialTheme.typography.bodySmall.copy(color = extColors.textPrimary),
                  cursorBrush = SolidColor(extColors.accent),
                  modifier = Modifier.fillMaxWidth().testTag("gif_search_input"),
                )
              }
              if (gifSearchQuery.isNotEmpty()) {
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = "پاک کردن جست‌وجو",
                  tint = extColors.textSecondary,
                  modifier =
                    Modifier.size(16.dp).clickable {
                      gifSearchQuery = ""
                      onlineResults = emptyList()
                    },
                )
              }
            }
          }

          Surface(
            shape = RoundedCornerShape(999.dp),
            color = extColors.accent,
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(999.dp))
                .clickable(onClick = onPickLocalGif)
                .testTag("gif_pick_local_button"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "افزودن گیف از گوشی",
                tint = Color.White,
                modifier = Modifier.size(14.dp),
              )
              Text(
                text = "گیف",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
              )
            }
          }
        }

        // Category chips
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .horizontalScroll(rememberScrollState())
              .padding(horizontal = 8.dp, vertical = 2.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          GIF_CATEGORIES.forEach { cat ->
            val selected = gifCategory == cat.id
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = if (selected) extColors.accentSoft else extColors.groupedBackground,
              border =
                BorderStroke(
                  0.6.dp,
                  if (selected) extColors.accent.copy(alpha = 0.5f) else extColors.cardBorder,
                ),
              modifier =
                Modifier.clip(RoundedCornerShape(999.dp))
                  .clickable { gifCategory = cat.id }
                  .testTag("gif_cat_${cat.id}"),
            ) {
              Text(
                text = cat.label,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) extColors.accentText else extColors.textSecondary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              )
            }
          }
        }

        HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)

        if (displayedGifs.isEmpty()) {
          Box(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp),
            contentAlignment = Alignment.Center,
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text =
                  if (gifCategory == "saved") "هنوز گیفی ذخیره نکرده‌اید"
                  else "گیفی پیدا نشد",
                style = MaterialTheme.typography.bodySmall,
                color = extColors.textSecondary,
              )
              TextButton(onClick = onPickLocalGif) {
                Text("انتخاب گیف از گوشی")
              }
            }
          }
        } else {
          LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.weight(1f).fillMaxWidth(),
          ) {
            items(
              items = displayedGifs,
              key = { "${gifCategory}_${it.url}" },
              contentType = { "gif" },
            ) { item ->
              val isSaved = remember(savedGifs, item.url) { savedGifs.any { it.url == item.url } }
              val previewModel =
                remember(item.previewUrl, context) {
                  ImageRequest.Builder(context)
                    .data(item.previewUrl.ifBlank { item.url })
                    .allowHardware(false)
                    .repeatCount(-1)
                    .precision(Precision.INEXACT)
                    .crossfade(false)
                    .build()
                }
              Box(
                modifier =
                  Modifier.fillMaxWidth()
                    .aspectRatio(1.12f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(extColors.groupedBackground)
                    .combinedClickable(
                      onClick = { onGifSelected(item) },
                      onLongClick = { if (isSaved) gifPendingDelete = item },
                    )
                    .testTag("gif_grid_item"),
              ) {
                AsyncImage(
                  model = previewModel,
                  contentDescription = item.title.ifBlank { "گیف" },
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize(),
                )
                Surface(
                  color = Color.Black.copy(alpha = 0.56f),
                  shape = RoundedCornerShape(6.dp),
                  modifier = Modifier.align(Alignment.TopStart).padding(4.dp),
                ) {
                  Text(
                    text = if (isSaved) "★ GIF" else "GIF",
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                  )
                }
              }
            }
          }
        }
      }
    }

    // Subtle Telegram-style bottom mode switcher bar
    HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)
    Row(
      modifier = Modifier.fillMaxWidth().height(34.dp).padding(horizontal = 12.dp),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val tabs = listOf(EmojiPanelMode.EMOJI to "ایموجی", EmojiPanelMode.GIF to "GIF")
      Row(
        modifier =
          Modifier.clip(RoundedCornerShape(999.dp))
            .background(extColors.groupedBackground)
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        tabs.forEach { (mode, label) ->
          val active = panelMode == mode
          Box(
            modifier =
              Modifier.clip(RoundedCornerShape(999.dp))
                .background(if (active) extColors.accentSoft else Color.Transparent)
                .clickable { panelMode = mode }
                .padding(horizontal = 16.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = label,
              fontSize = 11.sp,
              fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
              color = if (active) extColors.accentText else extColors.textSecondary,
            )
          }
        }
      }
    }
  }

  val deleteTarget = gifPendingDelete
  if (deleteTarget != null) {
    AlertDialog(
      onDismissRequest = { gifPendingDelete = null },
      title = { Text("حذف گیف ذخیره‌شده") },
      text = { Text("این گیف از فهرست گیف‌های ذخیره‌شده شما حذف شود؟") },
      confirmButton = {
        TextButton(
          onClick = {
            gifRepo.removeSavedGif(deleteTarget.url)
            gifPendingDelete = null
          }
        ) {
          Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("حذف", color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { gifPendingDelete = null }) { Text("انصراف") }
      },
    )
  }
}
