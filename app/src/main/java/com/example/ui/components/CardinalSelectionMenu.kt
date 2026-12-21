package com.example.ui.components

import android.os.Build
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.text.contextmenu.builder.item
import androidx.compose.foundation.text.contextmenu.modifier.appendTextContextMenuComponents
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.text.TextRange

data class TextFormatMenuItem(
  val id: Int,
  val title: String,
  val onClick: () -> Unit,
)

private sealed interface CardinalFmtKey {
  data object Bold : CardinalFmtKey
  data object Italic : CardinalFmtKey
  data object Strike : CardinalFmtKey
  data object Mono : CardinalFmtKey
  data object CodeBlock : CardinalFmtKey
  data object Spoiler : CardinalFmtKey
  data object Quote : CardinalFmtKey
}

fun applyMarkdownToState(
  state: TextFieldState,
  prefix: String,
  suffix: String,
  placeholder: String,
  maxLength: Int = 4096,
): String? {
  val currentText = state.text.toString()
  val sel = state.selection
  val start = sel.min.coerceIn(0, currentText.length)
  val end = sel.max.coerceIn(start, currentText.length)
  val selected = currentText.substring(start, end)
  val inner = selected.ifEmpty { placeholder }
  val inserted = "$prefix$inner$suffix"
  val candidateLength = currentText.length - (end - start) + inserted.length
  if (candidateLength > maxLength) return null
  val newSelStart = start + prefix.length
  val newSelEnd = newSelStart + inner.length
  state.edit {
    replace(start, end, inserted)
    selection =
      if (selected.isEmpty()) TextRange(newSelStart, newSelEnd)
      else TextRange(start + inserted.length)
  }
  return state.text.toString()
}

fun applyQuoteToState(
  state: TextFieldState,
  maxLength: Int = 4096,
): String? {
  val currentText = state.text.toString()
  val sel = state.selection
  val start = sel.min.coerceIn(0, currentText.length)
  val end = sel.max.coerceIn(start, currentText.length)
  val selected = currentText.substring(start, end).ifEmpty { "نقل‌قول" }
  val quoted = selected.lines().joinToString("\n") { line -> if (line.startsWith("> ")) line else "> $line" }
  val candidateLength = currentText.length - (end - start) + quoted.length
  if (candidateLength > maxLength) return null
  state.edit {
    replace(start, end, quoted)
    selection = TextRange(start + quoted.length)
  }
  return state.text.toString()
}

/**
 * Appends Cardinal Markdown formatting actions directly into Compose Foundation 1.11.4's
 * native floating text selection context menu (`ActionMode` overflow ⋮) when text is selected.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.cardinalTextFormattingMenu(
  textFieldState: TextFieldState,
  onTextChanged: (String) -> Unit,
): Modifier =
  this.appendTextContextMenuComponents {
    if (textFieldState.selection.length <= 0) return@appendTextContextMenuComponents
    separator()
    item(key = CardinalFmtKey.Bold, label = "پررنگ") {
      applyMarkdownToState(textFieldState, "**", "**", "متن پررنگ")?.let(onTextChanged)
      close()
    }
    item(key = CardinalFmtKey.Italic, label = "مورب") {
      applyMarkdownToState(textFieldState, "*", "*", "متن مورب")?.let(onTextChanged)
      close()
    }
    item(key = CardinalFmtKey.Strike, label = "خط‌خورده") {
      applyMarkdownToState(textFieldState, "~~", "~~", "خط‌خورده")?.let(onTextChanged)
      close()
    }
    item(key = CardinalFmtKey.Mono, label = "تک‌فاصله (مونو)") {
      applyMarkdownToState(textFieldState, "`", "`", "code")?.let(onTextChanged)
      close()
    }
    item(key = CardinalFmtKey.CodeBlock, label = "بلوک کد") {
      applyMarkdownToState(textFieldState, "```\n", "\n```", "code")?.let(onTextChanged)
      close()
    }
    item(key = CardinalFmtKey.Spoiler, label = "اسپویلر") {
      applyMarkdownToState(textFieldState, "||", "||", "متن مخفی")?.let(onTextChanged)
      close()
    }
    item(key = CardinalFmtKey.Quote, label = "نقل‌قول") {
      applyQuoteToState(textFieldState)?.let(onTextChanged)
      close()
    }
  }

/**
 * Custom Android [TextToolbar] fallback used strictly when
 * `ComposeFoundationFlags.isNewContextMenuEnabled` is false.
 */
class CardinalAndroidTextToolbar(
  private val view: View,
  private val hasSelection: () -> Boolean,
  private val formatItemsProvider: () -> List<TextFormatMenuItem>,
) : TextToolbar {

  private var actionMode: ActionMode? = null
  private var currentRect: Rect = Rect.Zero
  private var onCopyRequested: (() -> Unit)? = null
  private var onPasteRequested: (() -> Unit)? = null
  private var onCutRequested: (() -> Unit)? = null
  private var onSelectAllRequested: (() -> Unit)? = null
  private var activeFormatItems: List<TextFormatMenuItem> = emptyList()

  override var status: TextToolbarStatus = TextToolbarStatus.Hidden
    private set

  override fun showMenu(
    rect: Rect,
    onCopyRequested: (() -> Unit)?,
    onPasteRequested: (() -> Unit)?,
    onCutRequested: (() -> Unit)?,
    onSelectAllRequested: (() -> Unit)?,
  ) {
    currentRect = rect
    this.onCopyRequested = onCopyRequested
    this.onPasteRequested = onPasteRequested
    this.onCutRequested = onCutRequested
    this.onSelectAllRequested = onSelectAllRequested
    activeFormatItems = if (hasSelection()) formatItemsProvider() else emptyList()

    val existing = actionMode
    if (existing != null) {
      existing.invalidate()
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        existing.invalidateContentRect()
      }
      return
    }

    status = TextToolbarStatus.Shown
    actionMode =
      runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
          view.startActionMode(floatingCallback, ActionMode.TYPE_FLOATING)
        } else {
          view.startActionMode(legacyCallback)
        }
      }.getOrNull()
    if (actionMode == null) {
      status = TextToolbarStatus.Hidden
    }
  }

  override fun hide() {
    status = TextToolbarStatus.Hidden
    runCatching { actionMode?.finish() }
    actionMode = null
  }

  private fun populateMenu(menu: Menu): Boolean {
    menu.clear()
    var order = 0
    if (onCopyRequested != null) {
      menu.add(Menu.NONE, ID_COPY, order++, android.R.string.copy)
        .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
    }
    if (onPasteRequested != null) {
      menu.add(Menu.NONE, ID_PASTE, order++, android.R.string.paste)
        .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
    }
    if (onCutRequested != null) {
      menu.add(Menu.NONE, ID_CUT, order++, android.R.string.cut)
        .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
    }
    if (onSelectAllRequested != null) {
      menu.add(Menu.NONE, ID_SELECT_ALL, order++, android.R.string.selectAll)
        .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
    }
    activeFormatItems = if (hasSelection()) formatItemsProvider() else emptyList()
    var fmtOrder = 10
    for (fmt in activeFormatItems) {
      menu.add(FORMAT_GROUP_ID, fmt.id, fmtOrder++, fmt.title)
        .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
    }
    return true
  }

  private fun handleItemClick(mode: ActionMode?, item: MenuItem?): Boolean {
    if (item == null) return false
    return when (item.itemId) {
      ID_COPY -> {
        onCopyRequested?.invoke()
        mode?.finish()
        true
      }
      ID_PASTE -> {
        onPasteRequested?.invoke()
        mode?.finish()
        true
      }
      ID_CUT -> {
        onCutRequested?.invoke()
        mode?.finish()
        true
      }
      ID_SELECT_ALL -> {
        onSelectAllRequested?.invoke()
        mode?.finish()
        true
      }
      else -> {
        val target = activeFormatItems.firstOrNull { it.id == item.itemId }
        if (target != null) {
          target.onClick()
          mode?.finish()
          true
        } else {
          false
        }
      }
    }
  }

  private val legacyCallback =
    object : ActionMode.Callback {
      override fun onCreateActionMode(mode: ActionMode?, menu: Menu?): Boolean {
        if (menu == null) return false
        return populateMenu(menu)
      }

      override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?): Boolean {
        if (menu == null) return false
        return populateMenu(menu)
      }

      override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?): Boolean =
        handleItemClick(mode, item)

      override fun onDestroyActionMode(mode: ActionMode?) {
        actionMode = null
        status = TextToolbarStatus.Hidden
      }
    }

  private val floatingCallback =
    object : ActionMode.Callback2() {
      override fun onCreateActionMode(mode: ActionMode?, menu: Menu?): Boolean {
        if (menu == null) return false
        return populateMenu(menu)
      }

      override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?): Boolean {
        if (menu == null) return false
        return populateMenu(menu)
      }

      override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?): Boolean =
        handleItemClick(mode, item)

      override fun onDestroyActionMode(mode: ActionMode?) {
        actionMode = null
        status = TextToolbarStatus.Hidden
      }

      override fun onGetContentRect(mode: ActionMode?, view: View?, outRect: android.graphics.Rect?) {
        outRect?.set(
          currentRect.left.toInt(),
          currentRect.top.toInt(),
          currentRect.right.toInt(),
          currentRect.bottom.toInt(),
        )
      }
    }

  private companion object {
    const val ID_COPY = 1
    const val ID_PASTE = 2
    const val ID_CUT = 3
    const val ID_SELECT_ALL = 4
    const val FORMAT_GROUP_ID = 200
  }
}
