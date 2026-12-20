package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Cardinal v3.0.1 Dark Palette (Telegram Android Modern Standard)
val DarkBg = Color(0xFF14171D)
val DarkSurfaceTop = Color(0xFF1C212A)
val DarkSurfaceVariant = Color(0xFF232934)
val DarkCanvas = Color(0xFF0E1116)
val DarkIncomingBubble = Color(0xFF1F2530)
val DarkOutgoingStart = Color(0xFF7B67DC)
val DarkOutgoingEnd = Color(0xFF6552C2)
val DarkOutgoingSolid = Color(0xFF6D59C9)
val DarkAccent = Color(0xFF8774E1)
val DarkAccentText = Color(0xFFA899F5)
val DarkTextPrimary = Color(0xFFF3F5F8)
val DarkTextSecondary = Color(0xFF949BA8)
val DarkTextDim = Color(0xFF717885)
val DarkOutgoingMeta = Color(0xFFDDD6FE)
val DarkDivider = Color(0xFF262C36)

// Cardinal v3.0.1 Light Palette (Telegram Android Crisp Light)
val LightBg = Color(0xFFF2F4F7)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFEBEFF4)
val LightCanvas = Color(0xFFD9E7DC)
val LightIncomingBubble = Color(0xFFFFFFFF)
val LightOutgoingBubble = Color(0xFFEFFDDE)
val LightAccent = Color(0xFF2AABEE)
val LightTextPrimary = Color(0xFF1A232E)
val LightTextSecondary = Color(0xFF687787)
val LightOutgoingMeta = Color(0xFF539E51)
val LightDivider = Color(0xFFE6EBF0)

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
