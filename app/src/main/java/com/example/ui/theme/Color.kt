package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Qraa's two themes, both built from the same idea: a quiet page, a warm ink, and one muted
// accent that carries the buttons. Light is warm paper, dark is soft charcoal.
//
// He picked these from renders: light is the warm paper he chose, dark is the charcoal one. The
// accent is terracotta in light and sage in dark, and neither page ever competes with the words.

// Light: warm paper
val PaperPage = Color(0xFFF7F3EC)
val PaperCard = Color(0xFFFFFDF8)
val PaperInk = Color(0xFF23201C)
val PaperMuted = Color(0xFF5E564A)
val PaperHighlight = Color(0xFFEFE3CB)
val PaperBorder = Color(0xFFE4DACA)
val PaperAccent = Color(0xFFB06A4A)
val PaperTrack = Color(0xFF8A7A66)

// Dark: soft charcoal
val NightPage = Color(0xFF17181A)
val NightCard = Color(0xFF202225)
val NightInk = Color(0xFF14161A)
val NightText = Color(0xFFE9E3D9)
val NightMuted = Color(0xFFA29A8D)
val NightHighlight = Color(0xFF2C302B)
val NightBorder = Color(0xFF2E3033)
val NightAccent = Color(0xFF93A67F)
val NightTrack = Color(0xFF7C8A7A)

// Warm sepia, the third reading choice he already had
val SepiaBg = Color(0xFFF6EFE0)
val SepiaCard = Color(0xFFFDF9F0)
val SepiaBorder = Color(0xFFE3D7BE)
val SepiaInk = Color(0xFF2B2216)
val SepiaMuted = Color(0xFF73624C)
val SepiaHighlight = Color(0xFFF5DF96)
val SepiaAccent = Color(0xFF8C5A1E)

val DangerRed = Color(0xFFE74C3C)
val EmeraldSuccess = Color(0xFF10B981)

/**
 * The letter tile on a story card. Muted on purpose: the covers used to be the loudest thing on
 * the library screen, and in a quiet palette that is the one place a strong colour still earns
 * its keep, so these are the palette's own tones rather than the old yellow and sky blue.
 */
val StoryCoverPairs = listOf(
    PaperAccent to PaperCard,
    Color(0xFF8A6A4F) to PaperCard,
    NightAccent to NightInk,
    Color(0xFF6E5546) to Color(0xFFF7F3EC),
    Color(0xFF7D7A5A) to Color(0xFFF7F3EC),
    Color(0xFF5F6B72) to Color(0xFFF7F3EC),
)
