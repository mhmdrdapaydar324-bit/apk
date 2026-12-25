package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Cardinal v3.5.3 Dark Palette (Refined Midnight Slate)
val DarkBg = Color(0xFF0D1118)
val DarkSurfaceTop = Color(0xFF141A24)
val DarkSurfaceVariant = Color(0xFF1A2230)
val DarkCanvas = Color(0xFF0A0E14)
val DarkIncomingBubble = Color(0xFF1A2230)
val DarkOutgoingStart = Color(0xFF7B67DC)
val DarkOutgoingEnd = Color(0xFF5E4BC4)
val DarkOutgoingSolid = Color(0xFF6D59C9)
val DarkAccent = Color(0xFF8B78E6)
val DarkAccentText = Color(0xFFAEA0FA)
val DarkTextPrimary = Color(0xFFF3F5F8)
val DarkTextSecondary = Color(0xFF96A0B0)
val DarkTextDim = Color(0xFF6E7787)
val DarkOutgoingMeta = Color(0xFFDDD6FE)
val DarkDivider = Color(0xFF212A38)

// Cardinal v3.5.3 Light Palette (Airy Crisp Light)
val LightBg = Color(0xFFF2F5F9)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFE8EDF5)
val LightCanvas = Color(0xFFDCE7E0)
val LightIncomingBubble = Color(0xFFFFFFFF)
val LightOutgoingBubble = Color(0xFFEBFCE0)
val LightAccent = Color(0xFF229ED9)
val LightTextPrimary = Color(0xFF16202A)
val LightTextSecondary = Color(0xFF647485)
val LightOutgoingMeta = Color(0xFF4F9A4D)
val LightDivider = Color(0xFFE4E9F1)

// Backward-compatible aliases (mapped to new clean brand accents)
val CardinalCrimson = LightAccent
val CardinalCrimsonBright = DarkAccent
val CardinalCrimsonDeep = Color(0xFF1B7DB0)
val CardinalRoseTint = Color(0xFFE0F4FD)
val CardinalSky = LightAccent
val CardinalSkyBright = DarkAccentText
val CardinalSkyTint = Color(0xFFE0F2FE)

// Semantic Accents
val VerifiedBlue = Color(0xFF2AABEE)
val PremiumYellow = Color(0xFFF5B427)
val PremiumGoldStart = Color(0xFFF5C451)
val PremiumGoldEnd = Color(0xFFD99B1E)
val PremiumRedStart = Color(0xFFFF4D6D)
val PremiumRedMid = Color(0xFFE11D48)
val PremiumRedEnd = Color(0xFF9F1239)
val OnlineEmerald = Color(0xFF4DCD5E)
val BannedRed = Color(0xFFEF5350)
val ReadTickBlue = Color(0xFF2AABEE)

// 8-color readable palette for group sender names
val SenderNamePaletteDark =
  listOf(
    Color(0xFF9B87F5),
    Color(0xFF58C7FA),
    Color(0xFF5EEAD4),
    Color(0xFF6EE7B7),
    Color(0xFFFCD34D),
    Color(0xFFFDBA74),
    Color(0xFFF9A8D4),
    Color(0xFFA5B4FC),
  )

val SenderNamePaletteLight =
  listOf(
    Color(0xFF6D28D9),
    Color(0xFF0284C7),
    Color(0xFF0D9488),
    Color(0xFF15803D),
    Color(0xFFB45309),
    Color(0xFFC2410C),
    Color(0xFFBE185D),
    Color(0xFF4338CA),
  )
