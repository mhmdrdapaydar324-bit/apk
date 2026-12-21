package com.example.ui.components

import android.graphics.Rect
import android.view.ViewTreeObserver
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp

/**
 * Returns the effective bottom IME height (in px, ALREADY excluding the navigation bar height)
 * to be consumed inside edge-to-edge layouts like UnifiedInputTray.
 *
 * Dual-source strategy:
 * 1. Primary: Jetpack Compose `WindowInsets.ime` minus `WindowInsets.navigationBars` (frame-accurate
 *    60/120fps animated IME on Android 11–16).
 * 2. MIUI / Android 10–12 Fallback: `decorView.getWindowVisibleDisplayFrame(rect)` via
 *    `ViewTreeObserver.OnGlobalLayoutListener`, ONLY active when `WindowInsets.ime` has never
 *    been reported on this view AND the Compose host view was NOT already shrunk by legacy
 *    `adjustResize` (eliminating any possibility of double-padding or stale floating insets).
 */
@Composable
fun rememberEffectiveImeOnlyBottomPx(): State<Int> {
  val density = LocalDensity.current
  val view = LocalView.current
  val rawImePx = WindowInsets.ime.getBottom(density)
  val rawNavPx = WindowInsets.navigationBars.getBottom(density)
  val minKeyboardPx = with(density) { 100.dp.roundToPx() }
  val primaryImeOnly = (rawImePx - rawNavPx).coerceAtLeast(0)

  val currentRawImePx by rememberUpdatedState(rawImePx)
  val currentRawNavPx by rememberUpdatedState(rawNavPx)

  var fallbackImeOnlyPx by remember(view) { mutableIntStateOf(0) }
  var sawNativeIme by remember(view) { mutableStateOf(false) }
  val currentSawNativeIme by rememberUpdatedState(sawNativeIme)

  SideEffect {
    if (primaryImeOnly > 0) {
      if (!sawNativeIme) sawNativeIme = true
      if (fallbackImeOnlyPx != 0) fallbackImeOnlyPx = 0
    }
  }

  DisposableEffect(view, minKeyboardPx) {
    val rect = Rect()
    val hostLocation = IntArray(2)
    val listener = ViewTreeObserver.OnGlobalLayoutListener {
      if (currentSawNativeIme || currentRawImePx > currentRawNavPx) {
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
          obscuredBottomPx > currentRawNavPx + minKeyboardPx &&
          overlapWithKeyboardPx > currentRawNavPx + minKeyboardPx / 2
        ) {
          (overlapWithKeyboardPx - currentRawNavPx).coerceAtLeast(0)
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
    }
  }

  val effective = if (primaryImeOnly > 0) primaryImeOnly else fallbackImeOnlyPx
  return rememberUpdatedState(effective)
}
