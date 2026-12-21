package com.example.ui.components

import android.graphics.Rect
import android.view.ViewTreeObserver
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp

/**
 * Returns the effective bottom IME height (in px, ALREADY excluding the navigation bar height)
 * to be consumed inside edge-to-edge layouts like UnifiedInputTray.
 *
 * Zero composition-time reads of `WindowInsets.ime` / `WindowInsets.navigationBars`: callers stay
 * completely skipped during 60/120fps keyboard animations, and only `.layout {}` / `snapshotFlow`
 * readers react per frame.
 */
@Composable
fun rememberEffectiveImeOnlyBottomPx(): State<Int> {
  val density = LocalDensity.current
  val view = LocalView.current
  val imeInsets = WindowInsets.ime
  val navInsets = WindowInsets.navigationBars
  val minKeyboardPx = remember(density) { with(density) { 100.dp.roundToPx() } }

  var fallbackImeOnlyPx by remember(view) { mutableIntStateOf(0) }
  var sawNativeIme by remember(view) { mutableStateOf(false) }

  val primaryImeOnlyState =
    remember(imeInsets, navInsets, density) {
      derivedStateOf {
        (imeInsets.getBottom(density) - navInsets.getBottom(density)).coerceAtLeast(0)
      }
    }

  LaunchedEffect(view, primaryImeOnlyState) {
    snapshotFlow { primaryImeOnlyState.value }.collect { primary ->
      if (primary > 0) {
        if (!sawNativeIme) sawNativeIme = true
        if (fallbackImeOnlyPx != 0) fallbackImeOnlyPx = 0
      }
    }
  }

  DisposableEffect(view, minKeyboardPx, imeInsets, navInsets, density) {
    val rect = Rect()
    val hostLocation = IntArray(2)
    val listener = ViewTreeObserver.OnGlobalLayoutListener {
      val currentNavPx = navInsets.getBottom(density)
      val currentImePx = imeInsets.getBottom(density)
      if (sawNativeIme || currentImePx > currentNavPx) {
        if (fallbackImeOnlyPx != 0) fallbackImeOnlyPx = 0
        return@OnGlobalLayoutListener
      }
      val root = view.rootView ?: return@OnGlobalLayoutListener
      val rootHeight = root.height
      if (rootHeight <= 0) return@OnGlobalLayoutListener
      root.getWindowVisibleDisplayFrame(rect)
      val obscuredBottomPx = (rootHeight - rect.bottom).coerceAtLeast(0)
      // Detect whether the OS already shrank our Compose view (legacy adjustResize).
      // If `view.height` is already close to `rect.height()`, the system already lifted the UI,
      // so we MUST NOT add extra spacer height (prevents double-padding).
      view.getLocationOnScreen(hostLocation)
      val hostBottomOnScreen = hostLocation[1] + view.height
      val overlapWithKeyboardPx = (hostBottomOnScreen - rect.bottom).coerceAtLeast(0)

      val computed =
        if (
          obscuredBottomPx > currentNavPx + minKeyboardPx &&
          overlapWithKeyboardPx > currentNavPx + minKeyboardPx / 2
        ) {
          (overlapWithKeyboardPx - currentNavPx).coerceAtLeast(0)
        } else {
          0
        }
      if (fallbackImeOnlyPx != computed) {
        fallbackImeOnlyPx = computed
      }
    }
    view.viewTreeObserver.addOnGlobalLayoutListener(listener)
    onDispose {
      if (view.viewTreeObserver.isAlive) {
        view.viewTreeObserver.removeOnGlobalLayoutListener(listener)
      }
      fallbackImeOnlyPx = 0
      sawNativeIme = false
    }
  }

  return remember(primaryImeOnlyState) {
    derivedStateOf {
      val primary = primaryImeOnlyState.value
      if (primary > 0) primary else fallbackImeOnlyPx
    }
  }
}
