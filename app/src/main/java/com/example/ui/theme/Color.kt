package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// JY Story signature palette (Sky Blue + Sun Yellow + Ink Black)
val SkyBlue = Color(0xFF38BDF8)
val SkyBlueDeep = Color(0xFF0284C7)
val SkyBlueLight = Color(0xFFE3F5FF)
val SkyBlueBorder = Color(0xFFCFEAF9)

val SunYellow = Color(0xFFFFD21F)
val SunYellowSoft = Color(0xFFFFF0A0)
val SunYellowMuted = Color(0xFFFFE566)

val InkBlack = Color(0xFF111111)
val SlateMuted = Color(0xFF5B6B78)
val CardWhite = Color(0xFFFFFFFF)

// Dark mode palette
val DarkBg = Color(0xFF0B0B0D)
val DarkCard = Color(0xFF18181B)
val DarkBorder = Color(0xFF2A2A30)
val DarkText = Color(0xFFF5F5F5)
val DarkMuted = Color(0xFF9A9AA3)
val DarkHighlight = Color(0xFF3A3200)

// Warm Sepia reading palette
val SepiaBg = Color(0xFFF6EFE0)
val SepiaCard = Color(0xFFFDF9F0)
val SepiaBorder = Color(0xFFE3D7BE)
val SepiaInk = Color(0xFF2B2216)
val SepiaMuted = Color(0xFF73624C)
val SepiaHighlight = Color(0xFFF5DF96)

val DangerRed = Color(0xFFE74C3C)
val EmeraldSuccess = Color(0xFF10B981)

val StoryCoverPairs = listOf(
    SunYellow to InkBlack,
    SkyBlue to InkBlack,
    InkBlack to SunYellow,
    Color(0xFF7DD3FC) to InkBlack,
    SunYellowMuted to InkBlack,
    SkyBlueDeep to Color.White,
)
