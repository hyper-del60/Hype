package com.mist.launcher

import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp

/** Chuna hua icon look + Monochrome/Duotone ke bane hue bitmaps ("look:key" -> bitmap). */
class IconStyle(val look: Int, val styled: Map<String, ImageBitmap>)

val LocalIconStyle = compositionLocalOf { IconStyle(LOOK_ORIGINAL, emptyMap()) }

// Monogram tiles: (tile ka dark rang, letter ka halka rang).
private val BadgePalette = listOf(
    Color(0xFF1F2B45) to Color(0xFF9DB7FF),
    Color(0xFF3A1E24) to Color(0xFFFF9AA4),
    Color(0xFF22304D) to Color(0xFFA6C1FF),
    Color(0xFF2A2D36) to Color(0xFFD0D4DE),
    Color(0xFF12332E) to Color(0xFF8FE3CF)
)

/** Icons ka size (1.0 = normal): Settings > Icon & app size se badalta hai. */
val LocalIconScale = compositionLocalOf { 1f }

/** App naam / text ka size (1.0 = normal). */
val LocalTextScale = compositionLocalOf { 1f }

/** Drawer, search, folders aur home ke icon-mode mein app ka icon, chune hue look ke hisaab se. */
@Composable
fun AppIcon(app: AppEntry, size: Dp, modifier: Modifier = Modifier) {
    val style = LocalIconStyle.current
    val theme = LocalTheme.current
    val s = size * LocalIconScale.current
    val shape = RoundedCornerShape(s * 0.32f)

    when (style.look) {
        LOOK_BADGE -> {
            val pair = BadgePalette[(app.packageName.hashCode() and 0x7FFFFFFF) % BadgePalette.size]
            val letter = app.label.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "#"
            Box(
                modifier = modifier
                    .size(s)
                    .clip(shape)
                    .background(pair.first),
                contentAlignment = Alignment.Center
            ) {
                MistText(
                    text = letter,
                    style = TextStyle(
                        color = pair.second,
                        fontSize = (s.value * 0.48f).sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
        }

        LOOK_MONO -> {
            val bmp = style.styled["$LOOK_MONO:${app.key}"]
            if (bmp != null) {
                // Outline safed bana hai; Ink (bright) theme par gehra rang.
                val ink = if (theme.darkIcons) Color(0xFF23262D) else Color(0xFFE9EDF5)
                Image(
                    bitmap = bmp,
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(ink),
                    modifier = modifier.size(s)
                )
            } else {
                OriginalIcon(app.icon, s, shape, modifier)
            }
        }

        LOOK_TINT -> {
            val bmp = style.styled["$LOOK_TINT:${app.key}"] ?: app.icon
            OriginalIcon(bmp, s, shape, modifier)
        }

        LOOK_TILE, LOOK_SLATE -> {
            // Tile bitmap background mein banta hai; tab tak original icon dikhta hai.
            val bmp = style.styled["${style.look}:${app.key}"] ?: app.icon
            OriginalIcon(bmp, s, shape, modifier)
        }

        LOOK_CLAY, LOOK_GRADIENT, LOOK_GLASS, LOOK_HYPER -> {
            // Pack icon apna squircle aur shadow khud banata hai, isliye clip nahi karte.
            val bmp = style.styled["${style.look}:${app.key}"]
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = null,
                    modifier = modifier.size(s)
                )
            } else {
                OriginalIcon(app.icon, s, shape, modifier)
            }
        }

        LOOK_TEXT -> Spacer(modifier.size(s))

        else -> OriginalIcon(app.icon, s, shape, modifier)
    }
}

@Composable
private fun OriginalIcon(
    icon: ImageBitmap?,
    size: Dp,
    shape: RoundedCornerShape,
    modifier: Modifier
) {
    if (icon != null) {
        Image(
            bitmap = icon,
            contentDescription = null,
            modifier = modifier
                .size(size)
                .clip(shape)
        )
    } else {
        Spacer(modifier.size(size))
    }
}

/** Drawer, search aur folders ka apna icon look. */
@Composable
fun DrawerIconStyle(state: LauncherState, content: @Composable () -> Unit) {
    val style = remember(state.drawerLook, state.styledIcons) { IconStyle(state.drawerLook, state.styledIcons) }
    CompositionLocalProvider(LocalIconStyle provides style, content = content)
}
