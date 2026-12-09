package com.temo.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration

/** TEMO palette. Light uses the brand greens; dark is matte black with green→olive accents. */
@Immutable
data class TemoColors(
    val dark: Boolean,
    val bg: Color,
    val card: Color,
    val sec: Color,
    val ink: Color,
    val mut: Color,
    val pri: Color,
    val onPri: Color,
    val line: Color,
    val danger: Color,
    val swOff: Color,
    /** Fill for switches, selections and primary buttons. */
    val on: Brush,
    val glass: Color,
    val glassBorder: Color,
    val wall: Color,
    val door: Color,
    val room: Color,
)

val LightColors = TemoColors(
    dark = false,
    bg = Color(0xFFEEF4EF),
    card = Color(0xFFFFFFFF),
    sec = Color(0xFFEEF4EF),
    ink = Color(0xFF14211A),
    mut = Color(0xFF56685D),
    pri = Color(0xFF2E7D5B),
    onPri = Color(0xFFFFFFFF),
    line = Color(0x1414211A),
    danger = Color(0xFFB3261E),
    swOff = Color(0xFFE3E8E4),
    on = Brush.linearGradient(listOf(Color(0xFF2E7D5B), Color(0xFF2E7D5B))),
    glass = Color(0x99FFFFFF),
    glassBorder = Color(0xCCFFFFFF),
    wall = Color(0xFF1B2A21),
    door = Color(0xFF8A9A90),
    room = Color(0xFF56685D),
)

val DarkColors = TemoColors(
    dark = true,
    bg = Color(0xFF0D0D0D),
    card = Color(0xFF161616),
    sec = Color(0xFF1C1C1C),
    ink = Color(0xFFEDEDED),
    mut = Color(0xFFA3A3A3),
    pri = Color(0xFF7CC096),
    onPri = Color(0xFF0B140F),
    line = Color(0x14FFFFFF),
    danger = Color(0xFFF08A80),
    swOff = Color(0xFF2B2B2B),
    on = Brush.linearGradient(listOf(Color(0xFF7CC096), Color(0xFF8FA65A))),
    glass = Color(0x9E181818),
    glassBorder = Color(0x1AFFFFFF),
    wall = Color(0xFFEDEDED),
    door = Color(0xFF7A7A7A),
    room = Color(0xFFA3A3A3),
)

val LocalColors = staticCompositionLocalOf { LightColors }
val LocalAr = staticCompositionLocalOf { false }

/** Pick the Arabic or English string, following the phone's language. */
@Composable
fun tr(ar: String, en: String): String = if (LocalAr.current) ar else en

@Composable
fun TemoTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ar = LocalConfiguration.current.locales[0].language == "ar"
    val c = if (dark) DarkColors else LightColors
    val scheme = if (dark) darkColorScheme(
        primary = c.pri, onPrimary = c.onPri, background = c.bg, surface = c.card,
        onBackground = c.ink, onSurface = c.ink, outline = c.line,
    ) else lightColorScheme(
        primary = c.pri, onPrimary = c.onPri, background = c.bg, surface = c.card,
        onBackground = c.ink, onSurface = c.ink, outline = c.line,
    )
    CompositionLocalProvider(LocalColors provides c, LocalAr provides ar) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
