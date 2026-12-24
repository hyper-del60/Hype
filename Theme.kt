package com.mist.launcher

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow

data class MistTheme(
    val name: String,
    val text: Color,
    val dim: Color,
    val faint: Color,
    val accent: Color,
    val field: Color,
    val drawerBg: Color,
    val sheetBg: Color,
    val scrim: Color,
    val scrimTop: Color,
    val scrimBottom: Color,
    val darkIcons: Boolean,
    val shadow: Shadow
)

private val softShadow = Shadow(Color(0x66000000), Offset(0f, 2f), 10f)
private val noShadow = Shadow(Color.Transparent, Offset.Zero, 0f)

val Themes: List<MistTheme> = listOf(
    MistTheme(
        name = "Mist",
        text = Color.White,
        dim = Color(0xB3FFFFFF),
        faint = Color(0x80FFFFFF),
        accent = Color.White,
        field = Color(0x22FFFFFF),
        drawerBg = Color(0xEB0E1014),
        sheetBg = Color(0xFF1B1E25),
        scrim = Color(0x99000000),
        scrimTop = Color(0x66000000),
        scrimBottom = Color(0x99000000),
        darkIcons = false,
        shadow = softShadow
    ),
    MistTheme(
        name = "Sunrise",
        text = Color(0xFFFFEBD9),
        dim = Color(0xB3FFEBD9),
        faint = Color(0x80FFEBD9),
        accent = Color(0xFFFFB36B),
        field = Color(0x22FFEBD9),
        drawerBg = Color(0xEB1A120E),
        sheetBg = Color(0xFF271B15),
        scrim = Color(0x99000000),
        scrimTop = Color(0x66000000),
        scrimBottom = Color(0x99000000),
        darkIcons = false,
        shadow = softShadow
    ),
    MistTheme(
        name = "Mint",
        text = Color(0xFFE6FFF3),
        dim = Color(0xB3E6FFF3),
        faint = Color(0x80E6FFF3),
        accent = Color(0xFF6BFFB8),
        field = Color(0x22E6FFF3),
        drawerBg = Color(0xEB0B1512),
        sheetBg = Color(0xFF14221C),
        scrim = Color(0x99000000),
        scrimTop = Color(0x66000000),
        scrimBottom = Color(0x99000000),
        darkIcons = false,
        shadow = softShadow
    ),
    // Dark text for bright wallpapers.
    MistTheme(
        name = "Ink",
        text = Color(0xFF101216),
        dim = Color(0xB3101216),
        faint = Color(0x80101216),
        accent = Color(0xFF3B5BFF),
        field = Color(0x1F101216),
        drawerBg = Color(0xF2F3F5F8),
        sheetBg = Color(0xFFFFFFFF),
        scrim = Color(0x66000000),
        scrimTop = Color(0x55FFFFFF),
        scrimBottom = Color(0x77FFFFFF),
        darkIcons = true,
        shadow = noShadow
    ),
    // True #000000 for OLED screens (also used automatically on Battery Saver if enabled).
    MistTheme(
        name = "OLED",
        text = Color.White,
        dim = Color(0xB3FFFFFF),
        faint = Color(0x80FFFFFF),
        accent = Color.White,
        field = Color(0x1FFFFFFF),
        drawerBg = Color(0xFF000000),
        sheetBg = Color(0xFF000000),
        scrim = Color(0xCC000000),
        scrimTop = Color(0x66000000),
        scrimBottom = Color(0xCC000000),
        darkIcons = false,
        shadow = noShadow
    )
)

val LocalTheme = staticCompositionLocalOf { Themes[0] }

/** Accent colour ke upar likhne wala text colour. */
val MistTheme.onAccent: Color
    get() = if (darkIcons) Color.White else Color(0xFF101216)

/** Drawer / search ke peeche halka parda: wallpaper dikhta rehta hai par text padha ja sakta hai. */
val MistTheme.listScrim: Color
    get() = if (darkIcons) Color(0x70FFFFFF) else Color(0x70000000)
