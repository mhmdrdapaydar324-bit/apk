package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.example.data.local.ThemeMode

@Immutable
data class CardinalExtendedColors(
  val isDark: Boolean,
  val listBackground: Color,
  val groupedBackground: Color,
  val topBarBackground: Color,
  val drawerBackground: Color,
  val drawerHeaderBackground: Color,
  val composerBackground: Color,
  val accent: Color,
  val accentText: Color,
  val accentSoft: Color,
  val textPrimary: Color,
  val textSecondary: Color,
  val textDim: Color,
  val outgoingBubbleStart: Color,
  val outgoingBubbleEnd: Color,
  val incomingBubble: Color,
  val outgoingText: Color,
  val incomingText: Color,
  val outgoingMeta: Color,
  val outgoingTickRead: Color,
  val outgoingLink: Color,
  val outgoingReplyBg: Color,
  val outgoingReplyBar: Color,
  val incomingReplyBg: Color,
  val incomingReplyBar: Color,
  val chatCanvasStart: Color,
  val chatCanvasEnd: Color,
  val chatPatternTint: Color,
  val chatPatternAlpha: Float,
  val datePillBg: Color,
  val divider: Color,
  val cardBorder: Color,
  val unreadBadge: Color,
  val mutedBadge: Color,
  val replyBar: Color,
  val heroGradientStart: Color,
  val heroGradientEnd: Color,
)

private val LightExtended =
  CardinalExtendedColors(
    isDark = false,
    listBackground = LightSurface,
    groupedBackground = LightBg,
    topBarBackground = LightSurface,
    drawerBackground = LightSurface,
    drawerHeaderBackground = LightAccent,
    composerBackground = LightSurface,
    accent = LightAccent,
    accentText = LightAccent,
    accentSoft = LightAccent.copy(alpha = 0.14f),
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    textDim = LightTextSecondary.copy(alpha = 0.85f),
    outgoingBubbleStart = LightOutgoingBubble,
    outgoingBubbleEnd = LightOutgoingBubble,
    incomingBubble = LightIncomingBubble,
    outgoingText = LightTextPrimary,
    incomingText = LightTextPrimary,
    outgoingMeta = LightOutgoingMeta,
    outgoingTickRead = Color(0xFF42A541),
    outgoingLink = Color(0xFF1F7FA3),
    outgoingReplyBg = Color(0xFF4FAE4E).copy(alpha = 0.12f),
    outgoingReplyBar = Color(0xFF4FAE4E),
    incomingReplyBg = LightAccent.copy(alpha = 0.10f),
    incomingReplyBar = LightAccent,
    chatCanvasStart = LightCanvas,
    chatCanvasEnd = LightCanvas,
    chatPatternTint = Color(0xFF2D4C38),
    chatPatternAlpha = 0.06f,
    datePillBg = Color(0xFF3D7098).copy(alpha = 0.45f),
    divider = LightDivider,
    cardBorder = LightDivider,
    unreadBadge = LightAccent,
    mutedBadge = Color(0xFFB3BCC5),
    replyBar = LightAccent,
    heroGradientStart = LightSurface,
    heroGradientEnd = LightSurface,
  )

private val DarkExtended =
  CardinalExtendedColors(
    isDark = true,
    listBackground = DarkBg,
    groupedBackground = DarkBg,
    topBarBackground = DarkSurfaceTop,
    drawerBackground = DarkSurfaceTop,
    drawerHeaderBackground = DarkSurfaceTop,
    composerBackground = DarkSurfaceTop,
    accent = DarkAccent,
    accentText = DarkAccentText,
    accentSoft = DarkAccent.copy(alpha = 0.16f),
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    textDim = DarkTextDim,
    outgoingBubbleStart = DarkOutgoingStart,
    outgoingBubbleEnd = DarkOutgoingEnd,
    incomingBubble = DarkIncomingBubble,
    outgoingText = Color.White,
    incomingText = DarkTextPrimary,
    outgoingMeta = DarkOutgoingMeta,
    outgoingTickRead = Color(0xFFEEE8FF),
    outgoingLink = Color(0xFFEDE9FE),
    outgoingReplyBg = Color.White.copy(alpha = 0.13f),
    outgoingReplyBar = Color.White,
    incomingReplyBg = DarkAccent.copy(alpha = 0.14f),
    incomingReplyBar = DarkAccent,
    chatCanvasStart = DarkCanvas,
    chatCanvasEnd = DarkCanvas,
    chatPatternTint = Color(0xFFE5EAF2),
    chatPatternAlpha = 0.045f,
    datePillBg = Color(0xFF1E242E).copy(alpha = 0.78f),
    divider = DarkDivider,
    cardBorder = DarkDivider,
    unreadBadge = DarkAccent,
    mutedBadge = Color(0xFF47505E),
    replyBar = DarkAccent,
    heroGradientStart = DarkSurfaceTop,
    heroGradientEnd = DarkSurfaceTop,
  )

val LocalCardinalColors = staticCompositionLocalOf { DarkExtended }

private val DarkColorScheme =
  darkColorScheme(
    primary = DarkAccent,
    onPrimary = Color.White,
    primaryContainer = DarkAccent.copy(alpha = 0.18f),
    onPrimaryContainer = DarkAccentText,
    secondary = DarkAccentText,
    onSecondary = Color(0xFF1A1530),
    secondaryContainer = DarkSurfaceVariant,
    onSecondaryContainer = DarkTextPrimary,
    background = DarkBg,
    onBackground = DarkTextPrimary,
    surface = DarkSurfaceTop,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkDivider,
    outlineVariant = DarkDivider,
    error = BannedRed,
    onError = Color.White,
  )

private val LightColorScheme =
  lightColorScheme(
    primary = LightAccent,
    onPrimary = Color.White,
    primaryContainer = LightAccent.copy(alpha = 0.14f),
    onPrimaryContainer = Color(0xFF0E6899),
    secondary = LightAccent,
    onSecondary = Color.White,
    secondaryContainer = LightSurfaceVariant,
    onSecondaryContainer = LightTextPrimary,
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = LightDivider,
    outlineVariant = LightDivider,
    error = BannedRed,
    onError = Color.White,
  )

@Composable
fun CardinalTheme(
  themeMode: ThemeMode = ThemeMode.DARK,
  content: @Composable () -> Unit,
) {
  val isDark =
    when (themeMode) {
      ThemeMode.SYSTEM -> isSystemInDarkTheme()
      ThemeMode.LIGHT -> false
      ThemeMode.DARK -> true
    }

  val colorScheme = if (isDark) DarkColorScheme else LightColorScheme
  val extended = if (isDark) DarkExtended else LightExtended

  CompositionLocalProvider(
    LocalCardinalColors provides extended,
    LocalLayoutDirection provides LayoutDirection.Rtl,
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = CardinalTypography,
      content = content,
    )
  }
}
