package com.mist.launcher

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Har cheez ka apna on/off. Default: sab on. */
class FeatureSwitches(private val prefs: SharedPreferences) {
    private val values = mutableStateMapOf<String, Boolean>().apply {
        listOf("clock", "apps", "notif", "shade", "up", "down", "right")
            .forEach { put(it, prefs.getBoolean("sw_$it", true)) }
    }

    fun on(key: String): Boolean = values[key] ?: true

    fun put(key: String, value: Boolean) {
        values[key] = value
        prefs.edit().putBoolean("sw_$key", value).apply()
    }
}

@Composable
private fun SwitchSummaryCard(activeCount: Int, totalCount: Int) {
    val theme = LocalTheme.current
    val shape = RoundedCornerShape(26.dp)
    val frac = (activeCount.toFloat() / totalCount.coerceAtLeast(1)).coerceIn(0f, 1f)

    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(spatialGlassFill(active = false))
            .border(1.dp, spatialRimBrush(active = false), shape)
            .padding(16.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MistText(
                text = "Active controls",
                style = TextStyle(color = theme.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            )
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(theme.accent.copy(alpha = 0.22f))
                    .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                MistText(
                    text = "$activeCount / $totalCount on",
                    style = TextStyle(color = theme.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.10f))
                .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
        ) {
            Box(
                Modifier
                    .weight(frac.coerceAtLeast(0.001f))
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(
                            listOf(theme.accent.copy(alpha = 0.65f), theme.accent)
                        )
                    )
            )
            if (frac < 1f) {
                Box(Modifier.weight((1f - frac).coerceAtLeast(0.001f)).height(8.dp))
            }
        }
    }
}

@Composable
private fun Item(
    title: String,
    hint: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    icon: @Composable (Color) -> Unit
) {
    ToggleRow(title = title, subtitle = hint, checked = checked, onChange = onChange, icon = icon)
}

@Composable
internal fun SwitchesPage(state: LauncherState) {
    val sw = state.sw
    val allStates = listOf(
        sw.on("clock"),
        sw.on("apps"),
        sw.on("notif"),
        sw.on("shade"),
        state.tilesOn,
        state.widgets.master,
        sw.on("up"),
        sw.on("down"),
        sw.on("right"),
        state.railHome,
        state.railDrawer,
        state.showDots,
        state.plugAndPlay,
        state.focusMode
    )
    val activeCount = allStates.count { it }

    PageScaffold(title = "On / Off", subtitle = "Spatial control center") {
        SwitchSummaryCard(activeCount = activeCount, totalCount = allStates.size)

        GroupLabel("HOME SCREEN")
        GroupCard {
            Item("Clock", null, sw.on("clock"), { sw.put("clock", it) }) { tint ->
                SGlyphIcon(SGlyph.HOURGLASS, tint, Modifier.size(20.dp))
            }
            RowDivider()
            Item("Home apps", "Pinned apps", sw.on("apps"), { sw.put("apps", it) }) { tint ->
                SGlyphIcon(SGlyph.HOME, tint, Modifier.size(20.dp))
            }
            RowDivider()
            Item("Notification previews", "Under home apps", sw.on("notif"), { sw.put("notif", it) }) { tint ->
                SGlyphIcon(SGlyph.BELL, tint, Modifier.size(20.dp))
            }
            RowDivider()
            Item("Wallpaper shade", "Soft top and bottom gradient", sw.on("shade"), { sw.put("shade", it) }) { tint ->
                SGlyphIcon(SGlyph.PALETTE, tint, Modifier.size(20.dp))
            }
            RowDivider()
            Item("Folder tiles", null, state.tilesOn, { state.updateTilesOn(it) }) { tint ->
                SGlyphIcon(SGlyph.GRID, tint, Modifier.size(20.dp))
            }
            RowDivider()
            Item("Widgets", "All widgets together", state.widgets.master, { state.widgets.updateMaster(it) }) { tint ->
                SGlyphIcon(SGlyph.SPARK, tint, Modifier.size(20.dp))
            }
        }

        GroupLabel("GESTURES")
        GroupCard {
            Item(
                "Swipe up",
                "App drawer. If off, hold empty home for this page",
                sw.on("up"),
                { sw.put("up", it) }
            ) { tint -> SGlyphIcon(SGlyph.APPS, tint, Modifier.size(20.dp)) }
            RowDivider()
            Item("Swipe down", "Search or notifications", sw.on("down"), { sw.put("down", it) }) { tint ->
                GlyphIcon(Glyph.SEARCH, tint, Modifier.size(20.dp))
            }
            RowDivider()
            Item("Swipe right", "Folders", sw.on("right"), { sw.put("right", it) }) { tint ->
                SGlyphIcon(SGlyph.GRID, tint, Modifier.size(20.dp))
            }
        }

        GroupLabel("FEATURES")
        GroupCard {
            Item("A-Z bar on home", null, state.railHome, { state.updateRailHome(it) }) { tint ->
                GlyphIcon(Glyph.STAR, tint, Modifier.size(20.dp))
            }
            RowDivider()
            Item("A-Z bar in drawer", null, state.railDrawer, { state.updateRailDrawer(it) }) { tint ->
                GlyphIcon(Glyph.STAR, tint, Modifier.size(20.dp))
            }
            RowDivider()
            Item("Notification dots", null, state.showDots, { state.updateShowDots(it) }) { tint ->
                GlyphIcon(Glyph.DOTS, tint, Modifier.size(20.dp))
            }
            RowDivider()
            Item("Plug and play", "Music apps with headphones", state.plugAndPlay, { state.updatePlugAndPlay(it) }) { tint ->
                SGlyphIcon(SGlyph.HEADPHONES, tint, Modifier.size(20.dp))
            }
            RowDivider()
            Item("Focus mode", null, state.focusMode, { state.updateFocusMode(it) }) { tint ->
                GlyphIcon(Glyph.FOCUS, tint, Modifier.size(20.dp))
            }
        }
        Footer("Each widget has its own switch in Settings > Widgets.")
    }
}
