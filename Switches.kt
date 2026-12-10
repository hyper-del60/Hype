package com.mist.launcher

import android.content.SharedPreferences
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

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
private fun Item(title: String, hint: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    ToggleRow(title = title, subtitle = hint, checked = checked, onChange = onChange) { tint ->
        SGlyphIcon(SGlyph.HOME, tint, Modifier.size(20.dp))
    }
}

@Composable
internal fun SwitchesPage(state: LauncherState) {
    val sw = state.sw
    PageScaffold(title = "On / Off", subtitle = "Turn each thing on or off") {
        GroupLabel("HOME SCREEN")
        GroupCard {
            Item("Clock", null, sw.on("clock")) { sw.put("clock", it) }
            RowDivider()
            Item("Home apps", "Pinned apps", sw.on("apps")) { sw.put("apps", it) }
            RowDivider()
            Item("Notification previews", "Under home apps", sw.on("notif")) { sw.put("notif", it) }
            RowDivider()
            Item("Wallpaper shade", "Soft top and bottom gradient", sw.on("shade")) { sw.put("shade", it) }
            RowDivider()
            Item("Folder tiles", null, state.tilesOn) { state.updateTilesOn(it) }
            RowDivider()
            Item("Widgets", "All widgets together", state.widgets.master) { state.widgets.updateMaster(it) }
        }
        GroupLabel("GESTURES")
        GroupCard {
            Item("Swipe up", "App drawer. If off, hold empty home for this page", sw.on("up")) { sw.put("up", it) }
            RowDivider()
            Item("Swipe down", "Search or notifications", sw.on("down")) { sw.put("down", it) }
            RowDivider()
            Item("Swipe right", "Folders", sw.on("right")) { sw.put("right", it) }
        }
        GroupLabel("FEATURES")
        GroupCard {
            Item("A-Z bar on home", null, state.railHome) { state.updateRailHome(it) }
            RowDivider()
            Item("A-Z bar in drawer", null, state.railDrawer) { state.updateRailDrawer(it) }
            RowDivider()
            Item("Notification dots", null, state.showDots) { state.updateShowDots(it) }
            RowDivider()
            Item("Plug and play", "Music apps with headphones", state.plugAndPlay) { state.updatePlugAndPlay(it) }
            RowDivider()
            Item("Focus mode", null, state.focusMode) { state.updateFocusMode(it) }
        }
        Footer("Each widget has its own switch in Settings > Widgets.")
    }
}
