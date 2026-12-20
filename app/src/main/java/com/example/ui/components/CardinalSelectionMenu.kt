package com.example.ui.components

import android.os.Build
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus

data class TextFormatMenuItem(
  val id: Int,
  val title: String,
  val onClick: () -> Unit,
)

/**
 * Custom Android [TextToolbar] that preserves native system Copy/Cut/Paste/Select All
 * actions inside a floating [ActionMode] and appends Cardinal Markdown formatting items
 * strictly to the native overflow (⋮) menu using [MenuItem.SHOW_AS_ACTION_NEVER].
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
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        view.startActionMode(floatingCallback, ActionMode.TYPE_FLOATING)
      } else {
        view.startActionMode(legacyCallback)
      }
    if (actionMode == null) {
      status = TextToolbarStatus.Hidden
    }
  }

  override fun hide() {
    status = TextToolbarStatus.Hidden
    actionMode?.finish()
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
