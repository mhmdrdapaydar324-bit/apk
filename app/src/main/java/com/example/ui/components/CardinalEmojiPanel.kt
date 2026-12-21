package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalCardinalColors
import java.text.BreakIterator

private data class EmojiCategory(
  val id: String,
  val icon: String,
  val label: String,
  val emojis: List<String>,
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

@Composable
fun CardinalEmojiPanel(
  recentEmojis: List<String>,
  height: Dp,
  onEmojiSelected: (String) -> Unit,
  onBackspace: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val extColors = LocalCardinalColors.current
  var selectedCategoryId by remember {
    mutableStateOf(if (recentEmojis.size >= 8) "recent" else "smileys")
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

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .height(height)
        .background(extColors.topBarBackground)
        .testTag("emoji_pack_panel"),
  ) {
    HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)

    // Compact 8-tab category strip + Backspace button
    Row(
      modifier = Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      EMOJI_CATEGORIES.forEach { cat ->
        val isSelected = cat.id == activeCategory.id
        Box(
          modifier =
            Modifier.weight(1f)
              .fillMaxHeight()
              .padding(vertical = 4.dp, horizontal = 1.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(if (isSelected) extColors.accentSoft else Color.Transparent)
              .clickable { selectedCategoryId = cat.id }
              .testTag("emoji_cat_${cat.id}"),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = cat.icon,
            fontSize = 18.sp,
            textAlign = TextAlign.Center,
          )
        }
      }
      IconButton(
        onClick = onBackspace,
        modifier = Modifier.testTag("emoji_backspace_button"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Outlined.Backspace,
          contentDescription = "پاک کردن",
          tint = extColors.textSecondary,
          modifier = Modifier.size(20.dp),
        )
      }
    }

    HorizontalDivider(thickness = 0.5.dp, color = extColors.divider)

    if (activeEmojis.isEmpty()) {
      Box(
        modifier = Modifier.fillMaxSize(),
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
        modifier = Modifier.fillMaxSize(),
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
  }
}
