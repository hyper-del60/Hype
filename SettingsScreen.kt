package com.mist.launcher

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val LimitValues = listOf(0, 15, 30, 60, 120)
private val LimitLabels = listOf("Off", "15m", "30m", "1h", "2h")
private val DimLabels = listOf("Off", "Soft", "Strong")
private val SizeLabels = listOf("Small", "Medium", "Large")
private val SwipeLabels = listOf("Search", "Notifications")
private val HomeLabels = listOf("Names", "Icon + name", "Icon above name")
private val ClockLabels = listOf("Minimal", "Stacked", "Classic", "Typography", "Geo ring", "Split card")
private val AlignLabels = listOf("Center", "Left")
private val TileShapeLabels = listOf("Pill", "Rounded", "Angled", "Square")
private val TileGlassLabels = listOf("Clear", "Soft", "Frosted", "Solid")

/**
 * Mist settings: ek central hub (grouped list) aur uske child pages.
 * Header bada title hai jo scroll par chhoti sticky bar ban jaata hai,
 * aur Back / Close neeche thumb ki pahunch mein hai.
 */
@Composable
fun SettingsScreen(state: LauncherState) {
    val theme = LocalTheme.current
    val page = state.settingsPage

    Box(
        Modifier
            .fillMaxSize()
            .background(theme.drawerBg)
            // Peeche ka drawer / home touch na le.
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                if (targetState != null) {
                    (fadeIn() + slideInHorizontally { it / 6 }) togetherWith
                        (fadeOut() + slideOutHorizontally { -it / 6 })
                } else {
                    (fadeIn() + slideInHorizontally { -it / 6 }) togetherWith
                        (fadeOut() + slideOutHorizontally { it / 6 })
                }
            },
            label = "settings-page"
        ) { current ->
            when (current) {
                "appearance" -> AppearancePage(state)
                "home" -> HomePage(state)
                "apps" -> AppsPage(state)
                "size" -> SizePage(state)
                "tiles" -> TilesPage(state)
                "widgets" -> WidgetsPage(state)
                "notifications" -> NotificationsPage(state)
                "usage" -> UsagePage(state)
                "switches" -> SwitchesPage(state)
                "focus" -> FocusPage(state)
                "search" -> SearchPage(state)
                "gestures" -> GesturesPage(state)
                "backup" -> BackupPage(state)
                else -> if (current != null && current.startsWith("widget:")) {
                    WidgetDetailPage(state, current.removePrefix("widget:"))
                } else {
                    HubPage(state)
                }
            }
        }

        BottomBar(Modifier.align(Alignment.BottomCenter)) {
            if (page == null) {
                BarButton(label = "Close", onClick = { state.closeSettings() }) { tint ->
                    SGlyphIcon(SGlyph.CLOSE, tint, Modifier.size(20.dp))
                }
                BarButton(
                    label = if (state.focusMode) "Focus on" else "Focus off",
                    onClick = { state.updateFocusMode(!state.focusMode) },
                    active = state.focusMode
                ) { tint ->
                    GlyphIcon(Glyph.FOCUS, tint, Modifier.size(20.dp))
                }
            } else {
                BarButton(
                    label = "Back",
                    onClick = {
                        state.settingsPage = if (page.startsWith("widget:")) "widgets" else null
                    }
                ) { tint ->
                    SGlyphIcon(SGlyph.BACK, tint, Modifier.size(20.dp))
                }
            }
        }
    }
}

// ---------------------------------------------------------------- hub

@Composable
private fun HubPage(state: LauncherState) {
    val theme = LocalTheme.current
    val ex = state.extras
    val fontName = MistFonts[state.fontIndex.coerceIn(0, MistFonts.lastIndex)].name
    val lookName = IconLookNames.getOrElse(state.iconLook) { "" }
    val limitIndex = LimitValues.indexOf(state.usageLimitMin).coerceAtLeast(0)
    val searchSummary = listOfNotNull(
        if (ex.searchMath) "Calculator" else null,
        if (ex.searchContacts && ex.contactsGranted) "Contacts" else null,
        if (ex.searchWeb) "Web" else null
    ).ifEmpty { listOf("Apps only") }.joinToString(" \u00B7 ")
    val focusSummary = (if (state.focusMode) "On" else "Off") +
        (if (ex.schedOn) " \u00B7 ${fmtTime(ex.schedStart)} to ${fmtTime(ex.schedEnd)}" else "")

    PageScaffold(title = "Settings", subtitle = "Mist Launcher") {
        PresetCard(state)

        GroupLabel("CONTROLS")
        GroupCard {
            NavRow(
                title = "On / Off",
                subtitle = "Turn each thing on or off",
                onClick = { state.settingsPage = "switches" }
            ) { tint -> SGlyphIcon(SGlyph.HOME, tint, Modifier.size(20.dp)) }
        }

        GroupLabel("LOOK & FEEL")
        GroupCard {
            NavRow(
                title = "Appearance",
                subtitle = "${theme.name} \u00B7 $lookName \u00B7 $fontName",
                onClick = { state.settingsPage = "appearance" }
            ) { tint -> SGlyphIcon(SGlyph.PALETTE, tint, Modifier.size(20.dp)) }
            RowDivider()
            NavRow(
                title = "Icon & app size",
                subtitle = "Home ${pctOf(state.iconScale)} \u00B7 Drawer ${pctOf(state.drawerIconScale)}",
                onClick = { state.settingsPage = "size" }
            ) { tint -> SGlyphIcon(SGlyph.APPS, tint, Modifier.size(20.dp)) }
            RowDivider()
            NavRow(
                title = "Folder tiles",
                subtitle = if (state.tilesOn) {
                    "On \u00B7 ${TileShapeLabels.getOrElse(state.tileShape) { "" }} \u00B7 ${pctOf(state.tileScale)}"
                } else {
                    "Off \u00B7 glass tiles on home"
                },
                onClick = { state.settingsPage = "tiles" }
            ) { tint -> SGlyphIcon(SGlyph.PALETTE, tint, Modifier.size(20.dp)) }
        }

        GroupLabel("HOME SCREEN")
        GroupCard {
            NavRow(
                title = "Home screen",
                subtitle = "${HomeLabels.getOrElse(state.homeStyle) { "" }} \u00B7 ${ClockLabels.getOrElse(state.clockStyle) { "" }} clock",
                onClick = { state.settingsPage = "home" }
            ) { tint -> SGlyphIcon(SGlyph.HOME, tint, Modifier.size(20.dp)) }
            RowDivider()
            NavRow(
                title = "Widgets",
                subtitle = if (state.widgets.activeCount == 0) {
                    "Clock, timer, stats, weather and more"
                } else {
                    "${state.widgets.activeCount} on home \u00B7 design, size and position"
                },
                onClick = { state.settingsPage = "widgets" }
            ) { tint -> SGlyphIcon(SGlyph.PALETTE, tint, Modifier.size(20.dp)) }
            RowDivider()
            NavRow(
                title = "Gestures",
                subtitle = if (ex.doubleTapReady) "Double-tap to lock is on" else "Double-tap to lock",
                onClick = { state.settingsPage = "gestures" }
            ) { tint -> GlyphIcon(Glyph.SETTINGS, tint, Modifier.size(20.dp)) }
        }

        GroupLabel("APPS & SEARCH")
        GroupCard {
            NavRow(
                title = "App list",
                subtitle = "Wave scroller \u00B7 ${state.hiddenKeys.size} hidden \u00B7 recently installed",
                onClick = { state.settingsPage = "apps" }
            ) { tint -> SGlyphIcon(SGlyph.APPS, tint, Modifier.size(20.dp)) }
            RowDivider()
            NavRow(
                title = "Search",
                subtitle = searchSummary,
                onClick = { state.settingsPage = "search" }
            ) { tint -> GlyphIcon(Glyph.SEARCH, tint, Modifier.size(20.dp)) }
        }

        GroupLabel("FOCUS & LIMITS")
        GroupCard {
            NavRow(
                title = "Focus",
                subtitle = focusSummary,
                onClick = { state.settingsPage = "focus" }
            ) { tint -> GlyphIcon(Glyph.FOCUS, tint, Modifier.size(20.dp)) }
            RowDivider()
            NavRow(
                title = "Usage limits",
                subtitle = "Daily limit, per-app limits, this week",
                trailing = LimitLabels[limitIndex],
                onClick = { state.settingsPage = "usage" }
            ) { tint -> SGlyphIcon(SGlyph.HOURGLASS, tint, Modifier.size(20.dp)) }
        }

        GroupLabel("ALERTS & MUSIC")
        GroupCard {
            NavRow(
                title = "Notifications",
                subtitle = if (state.notifAccess) "Access granted" else "Access needed",
                onClick = { state.settingsPage = "notifications" }
            ) { tint -> SGlyphIcon(SGlyph.BELL, tint, Modifier.size(20.dp)) }
            RowDivider()
            ToggleRow(
                title = "Plug and play",
                subtitle = "Music apps on home when headphones connect",
                checked = state.plugAndPlay,
                onChange = { state.updatePlugAndPlay(it) }
            ) { tint -> SGlyphIcon(SGlyph.HEADPHONES, tint, Modifier.size(20.dp)) }
        }

        GroupLabel("DATA")
        GroupCard {
            NavRow(
                title = "Backup & restore",
                subtitle = "Save your whole setup to a file",
                onClick = { state.settingsPage = "backup" }
            ) { tint -> GlyphIcon(Glyph.RECENT, tint, Modifier.size(20.dp)) }
        }
    }
}

// ---------------------------------------------------------------- pages

@Composable
private fun AppearancePage(state: LauncherState) {
    val context = LocalContext.current
    val fontNames = remember { MistFonts.map { it.name } }
    // Har font chip apne hi font mein dikhta hai (preview).
    val fontFamilies = remember { MistFonts.map { loadFontFamily(context, it) } }

    PageScaffold(title = "Appearance", subtitle = "Theme, icons and font") {
        OptionBlock("THEME", "Ink = dark text, for bright wallpapers.") {
            Chips(Themes.map { it.name }, state.themeIndex, perRow = 4) { state.chooseTheme(it) }
        }
        AutoThemeBlock(state)
        OptionBlock("HOME ICON LOOK", "Home screen and folder tiles.") {
            Chips(IconLookNames, state.iconLook, perRow = 2) { state.updateIconLook(it) }
        }
        OptionBlock("HOME STYLE", "Icons show only in the two icon styles.") {
            Chips(HomeLabels, state.homeStyle, perRow = 2) { state.updateHomeStyle(it) }
        }
        OptionBlock("DRAWER ICON LOOK", "App drawer, search and folders.") {
            Chips(IconLookNames, state.drawerLook, perRow = 2) { state.updateDrawerLook(it) }
        }
        OptionBlock("DRAWER STYLE", "Layout of the app drawer.") {
            Chips(listOf("Icon + name", "Names", "Icon grid"), state.drawerStyle, perRow = 2) { state.updateDrawerStyle(it) }
        }
        OptionBlock("FONT", "Applies to the whole launcher, clock date format follows the font.") {
            Chips(fontNames, state.fontIndex, perRow = 2, families = fontFamilies) { state.updateFont(it) }
        }

        OledBlock(state)
    }
}

@Composable
private fun HomePage(state: LauncherState) {
    val context = LocalContext.current
    PageScaffold(title = "Home screen", subtitle = "Layout, clock and gestures") {
        OptionBlock(
            "PINNED APPS",
            "How pinned apps look on home. Up to ${LauncherState.MAX_PINNED} apps in every style. " +
                "With 8 icons the list scrolls if the screen is short."
        ) {
            Chips(HomeLabels, state.homeStyle, perRow = 2) { state.updateHomeStyle(it) }
        }
        OptionBlock("APPS POSITION", "Icon styles only. Center keeps the apps in the middle, Left moves them close to the left edge.") {
            Chips(AlignLabels, state.homeAlign) { state.updateHomeAlign(it) }
        }
        OptionBlock("WALLPAPER DIM", "Wallpaper dim makes text easier to read on busy wallpapers.") {
            Chips(DimLabels, state.dimLevel) { state.updateDim(it) }
        }
        OptionBlock("TEXT SIZE", "App name size on the home screen. For fine control use Icon & app size.") {
            Chips(SizeLabels, state.textSizeLevel) { state.updateTextSize(it) }
        }
        OptionBlock("SWIPE DOWN", "What swiping down on the home screen does.") {
            Chips(SwipeLabels, if (state.swipeDownSearch) 0 else 1, perRow = 2) { state.updateSwipeDown(it == 0) }
        }
        OptionBlock("CLOCK", "Clock style on the home screen. Typography, Geo ring and Split card are the modern widgets. Tap the clock to open alarms.") {
            Chips(ClockLabels, state.clockStyle, perRow = 3) { state.updateClockStyle(it) }
        }

        GroupLabel("CLOCK POSITION")
        GroupCard {
            NavRow(
                title = "Move clock",
                subtitle = "Drag it anywhere on the home screen",
                onClick = { state.startClockMove() }
            ) { tint -> SGlyphIcon(SGlyph.HOME, tint, Modifier.size(20.dp)) }
            if (state.clockCustom) {
                RowDivider()
                NavRow(
                    title = "Reset position",
                    subtitle = "Back to the top-left corner",
                    onClick = { state.resetClock() }
                ) { tint -> SGlyphIcon(SGlyph.BACK, tint, Modifier.size(20.dp)) }
            }
        }
        Footer("You can also hold the clock on the home screen to move it.")

        GroupLabel("APP POSITIONS")
        GroupCard {
            NavRow(
                title = "Move apps",
                subtitle = "Drag pinned apps anywhere on the home screen",
                onClick = {
                    if (state.pinnedApps.isEmpty()) {
                        Toast.makeText(context, "Pin some apps to home first", Toast.LENGTH_SHORT).show()
                    } else {
                        state.startHomeMove()
                    }
                }
            ) { tint -> SGlyphIcon(SGlyph.HOME, tint, Modifier.size(20.dp)) }
            if (state.hasAppPos) {
                RowDivider()
                NavRow(
                    title = "Reset positions",
                    subtitle = "Back to the neat list",
                    onClick = { state.resetAppPos() }
                ) { tint -> SGlyphIcon(SGlyph.BACK, tint, Modifier.size(20.dp)) }
            }
        }
        Footer("You can also long-press a pinned app and choose Move on home.")

        GroupLabel("A-Z WAVE SCROLLER")
        GroupCard {
            ToggleRow(
                title = "On home screen",
                subtitle = "Wave rail on the right edge",
                checked = state.railHome,
                onChange = { state.updateRailHome(it) }
            ) { tint -> GlyphIcon(Glyph.STAR, tint, Modifier.size(20.dp)) }
        }
        Footer("The app list has its own switch in App list settings.")
    }
}

@Composable
private fun AppsPage(state: LauncherState) {
    PageScaffold(title = "App list", subtitle = "Scroller, hidden and recent apps") {
        GroupLabel("A-Z WAVE SCROLLER")
        GroupCard {
            ToggleRow(
                title = "In the app list",
                subtitle = "Wave rail on the right edge of the list",
                checked = state.railDrawer,
                onChange = { state.updateRailDrawer(it) }
            ) { tint -> GlyphIcon(Glyph.STAR, tint, Modifier.size(20.dp)) }
        }
        Footer("Turn it off here or on the home screen: each one has its own switch.")

        GroupLabel("LISTS")
        GroupCard {
            NavRow(
                title = "Show hidden apps",
                subtitle = "${state.hiddenKeys.size} hidden",
                onClick = { state.showHiddenApps() }
            ) { tint -> GlyphIcon(Glyph.HIDDEN, tint, Modifier.size(20.dp)) }
            RowDivider()
            NavRow(
                title = "Recently installed apps",
                subtitle = null,
                onClick = { state.showRecent() }
            ) { tint -> GlyphIcon(Glyph.RECENT, tint, Modifier.size(20.dp)) }
        }
        Footer("Hidden apps and recently installed apps live here now.")

        HiddenLockBlock(state)
        ShortcutsBlock(state)
    }
}

@Composable
private fun NotificationsPage(state: LauncherState) {
    val context = LocalContext.current

    PageScaffold(title = "Notifications", subtitle = "Home screen and app list") {
        GroupLabel("ON HOME")
        GroupCard {
            if (state.notifAccess) {
                NavRow(
                    title = "Notification access",
                    subtitle = null,
                    trailing = "Granted ✓",
                    showChevron = false,
                    onClick = { }
                ) { tint -> SGlyphIcon(SGlyph.BELL, tint, Modifier.size(20.dp)) }
            } else {
                NavRow(
                    title = "Grant notification access",
                    subtitle = "Needed to show notifications on home",
                    onClick = { Actions.openNotificationAccess(context) }
                ) { tint -> SGlyphIcon(SGlyph.BELL, tint, Modifier.size(20.dp)) }
                RowDivider()
                NavRow(
                    title = "Open Mist app info",
                    subtitle = null,
                    onClick = { Actions.appInfo(context, context.packageName) }
                ) { tint -> GlyphIcon(Glyph.SETTINGS, tint, Modifier.size(20.dp)) }
            }
        }
        Footer(
            "Shows the latest notification under your pinned apps. Tap it to read and reply." +
                if (state.notifAccess) {
                    ""
                } else {
                    " If the switch is greyed out: open Mist app info, tap ⋮ and choose Allow restricted settings, then try again."
                }
        )

        GroupLabel("APP LIST")
        GroupCard {
            ToggleRow(
                title = "Notification dots",
                subtitle = "Small dot next to apps with notifications",
                checked = state.showDots,
                onChange = { state.updateShowDots(it) }
            ) { tint -> GlyphIcon(Glyph.DOTS, tint, Modifier.size(20.dp)) }
            RowDivider()
            ToggleRow(
                title = "Notification count",
                subtitle = "A number instead of a dot when an app has several",
                checked = state.extras.notifCounts,
                onChange = { state.extras.updateNotifCounts(it) }
            ) { tint -> GlyphIcon(Glyph.DOTS, tint, Modifier.size(20.dp)) }
        }
    }
}

@Composable
private fun UsagePage(state: LauncherState) {
    val context = LocalContext.current
    val limitIndex = LimitValues.indexOf(state.usageLimitMin).coerceAtLeast(0)

    PageScaffold(title = "Usage limits", subtitle = "A gentle pause before busy apps") {
        OptionBlock(
            "DAILY LIMIT",
            "Gentle reminder before you open an app you've already used a lot today."
        ) {
            Chips(LimitLabels, limitIndex, perRow = 5) { state.updateUsageLimit(LimitValues[it]) }
        }
        UsageExtras(state)
        if (!state.usageAccess) {
            GroupLabel("ACCESS")
            GroupCard {
                NavRow(
                    title = "Grant usage access",
                    subtitle = "Needed to count today's app time",
                    onClick = { Actions.openUsageAccess(context) }
                ) { tint -> SGlyphIcon(SGlyph.HOURGLASS, tint, Modifier.size(20.dp)) }
            }
        }
    }
}

internal fun pctOf(v: Float): String = "${(v * 100f).roundToInt()}%"

@Composable
private fun SizePage(state: LauncherState) {
    PageScaffold(title = "Icon & app size", subtitle = "Home and app drawer, separately") {
        GroupLabel("HOME SCREEN")
        HomeSizePreview(state)

        OptionBlock(
            "HOME  ·  ICON SIZE  ·  ${pctOf(state.iconScale)}",
            "Icons on the home screen (icon styles)."
        ) {
            SizeSlider(
                value = state.iconScale,
                min = LauncherState.ICON_SCALE_MIN,
                max = LauncherState.ICON_SCALE_MAX
            ) { state.updateIconScale(snap(it)) }
        }

        OptionBlock(
            "HOME  ·  APP NAME SIZE  ·  ${pctOf(state.textScale)}",
            "App names on the home screen. Adds on top of Home screen > Text size."
        ) {
            SizeSlider(
                value = state.textScale,
                min = LauncherState.TEXT_SCALE_MIN,
                max = LauncherState.TEXT_SCALE_MAX
            ) { state.updateTextScale(snap(it)) }
        }

        GroupLabel("APP DRAWER")
        DrawerIconStyle(state) { DrawerSizePreview(state) }

        OptionBlock(
            "DRAWER  ·  ICON SIZE  ·  ${pctOf(state.drawerIconScale)}",
            "Icons in the app list, search and folders."
        ) {
            SizeSlider(
                value = state.drawerIconScale,
                min = LauncherState.ICON_SCALE_MIN,
                max = LauncherState.ICON_SCALE_MAX
            ) { state.updateDrawerIconScale(snap(it)) }
        }

        OptionBlock(
            "DRAWER  ·  APP NAME SIZE  ·  ${pctOf(state.drawerTextScale)}",
            "App names in the app list, search and folders."
        ) {
            SizeSlider(
                value = state.drawerTextScale,
                min = LauncherState.TEXT_SCALE_MIN,
                max = LauncherState.TEXT_SCALE_MAX
            ) { state.updateDrawerTextScale(snap(it)) }
        }

        GroupLabel("RESET")
        GroupCard {
            NavRow(
                title = "Reset sizes",
                subtitle = "Home and drawer back to 100%",
                onClick = { state.resetSizes() }
            ) { tint -> SGlyphIcon(SGlyph.BACK, tint, Modifier.size(20.dp)) }
        }
    }
}

/** 5% ke steps mein. */
internal fun snap(v: Float): Float = (v * 20f).roundToInt() / 20f

/** Home ka live preview: chune hue icon look aur home ke size mein 3 apps (icon ke neeche naam). */
@Composable
private fun HomeSizePreview(state: LauncherState) {
    val theme = LocalTheme.current
    val sample = state.drawerApps.take(3)
    GroupCard {
        CompositionLocalProvider(LocalIconScale provides state.iconScale) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 16.dp),
                verticalAlignment = Alignment.Top
            ) {
                sample.forEach { app ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        AppIcon(app, 52.dp)
                        Spacer(Modifier.height(6.dp))
                        MistText(
                            text = app.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                color = theme.text,
                                fontSize = (13f * state.textScale).sp,
                                fontWeight = FontWeight.Normal
                            )
                        )
                    }
                }
            }
        }
    }
}

/** App drawer ka live preview: drawer ke size mein 2 list rows. */
@Composable
private fun DrawerSizePreview(state: LauncherState) {
    val sample = state.drawerApps.take(2)
    GroupCard {
        CompositionLocalProvider(
            LocalIconScale provides state.drawerIconScale,
            LocalTextScale provides state.drawerTextScale
        ) {
            Column(Modifier.padding(vertical = 10.dp)) {
                sample.forEach { app ->
                    AppRow(app = app, dot = false, onClick = { }, onLongClick = { })
                }
            }
        }
    }
}

// ---------------------------------------------------------------- folder tiles

@Composable
private fun TilesPage(state: LauncherState) {
    PageScaffold(title = "Folder tiles", subtitle = "Glass tiles on your home screen") {
        GroupLabel("TILES")
        GroupCard {
            ToggleRow(
                title = "Show tiles on home",
                subtitle = "Your folders appear as tiles",
                checked = state.tilesOn,
                onChange = { state.updateTilesOn(it) }
            ) { tint -> SGlyphIcon(SGlyph.APPS, tint, Modifier.size(20.dp)) }
        }
        Footer(
            "Tiles come from your folders. Swipe right on home to make a folder, or hold an app and choose a folder. " +
                "Tap a tile's title to open folders."
        )

        GroupLabel("PREVIEW")
        TilePreview(state)

        OptionBlock("SHAPE", "Pill, rounded, angled (cut corners) or square.") {
            Chips(TileShapeLabels, state.tileShape, perRow = 4) { state.updateTileShape(it) }
        }

        OptionBlock(
            "SIZE  ·  ${pctOf(state.tileScale)}",
            "Tile, icons and text grow together. A tile never gets wider than the screen."
        ) {
            SizeSlider(
                value = state.tileScale,
                min = LauncherState.TILE_SCALE_MIN,
                max = LauncherState.TILE_SCALE_MAX
            ) { state.updateTileScale(snap(it)) }
        }

        OptionBlock("GLASS", "How see-through the tile is.") {
            Chips(TileGlassLabels, state.tileGlass, perRow = 4) { state.updateTileGlass(it) }
        }

        OptionBlock("NUMBER OF TILES", "How many folders show on home (first folders with apps).") {
            Chips(listOf("1", "2", "3"), state.tileCount - 1, perRow = 3) { state.updateTileCount(it + 1) }
        }

        OptionBlock("APPS PER TILE", "Apps shown in one line of a tile.") {
            Chips(listOf("3", "4", "5"), state.tileCols - 3, perRow = 3) { state.updateTileCols(it + 3) }
        }

        OptionBlock("POSITION", "Bottom of home, or just under the clock.") {
            Chips(listOf("Bottom", "Top"), if (state.tileTop) 1 else 0, perRow = 2) { state.updateTileTop(it == 1) }
        }

        GroupLabel("DETAILS")
        GroupCard {
            ToggleRow(
                title = "Border",
                subtitle = "Thin edge around the tile",
                checked = state.tileBorder,
                onChange = { state.updateTileBorder(it) }
            ) { tint -> SGlyphIcon(SGlyph.PALETTE, tint, Modifier.size(20.dp)) }
            RowDivider()
            ToggleRow(
                title = "Tile title",
                subtitle = "Folder name on top",
                checked = state.tileTitle,
                onChange = { state.updateTileTitle(it) }
            ) { tint -> SGlyphIcon(SGlyph.HOME, tint, Modifier.size(20.dp)) }
            RowDivider()
            ToggleRow(
                title = "App names",
                subtitle = "Name under each icon",
                checked = state.tileNames,
                onChange = { state.updateTileNames(it) }
            ) { tint -> SGlyphIcon(SGlyph.APPS, tint, Modifier.size(20.dp)) }
        }

        CompactFoldersBlock()

        GroupLabel("RESET")
        GroupCard {
            NavRow(
                title = "Reset tile style",
                subtitle = "Shape, size, glass and details",
                onClick = { state.resetTiles() }
            ) { tint -> SGlyphIcon(SGlyph.BACK, tint, Modifier.size(20.dp)) }
        }
    }
}

/** Live tile: pehla folder (agar hai) warna kuch sample apps. */
@Composable
private fun TilePreview(state: LauncherState) {
    val first = state.tileFolders().firstOrNull()
    val title = first?.first?.name ?: "Folder name"
    val apps = first?.second ?: state.drawerApps.take(state.tileCols)
    GroupCard {
        Column(Modifier.padding(vertical = 18.dp)) {
            FolderTile(state = state, title = title, apps = apps)
        }
    }
}

/** Seedha slider: ungli se khiskao ya kisi jagah tap karo. */
@Composable
internal fun SizeSlider(value: Float, min: Float, max: Float, onChange: (Float) -> Unit) {
    val theme = LocalTheme.current
    val frac = ((value - min) / (max - min)).coerceIn(0f, 1f)
    Box(
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            .pointerInput(min, max) {
                detectTapGestures { pos ->
                    val pad = 11.dp.toPx()
                    val f = ((pos.x - pad) / (size.width - 2f * pad)).coerceIn(0f, 1f)
                    onChange(min + (max - min) * f)
                }
            }
            .pointerInput(min, max) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val pad = 11.dp.toPx()
                    val f = ((change.position.x - pad) / (size.width - 2f * pad)).coerceIn(0f, 1f)
                    onChange(min + (max - min) * f)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .weight(frac.coerceAtLeast(0.001f))
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(theme.accent)
            )
            Box(
                Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(theme.accent)
            )
            Box(
                Modifier
                    .weight((1f - frac).coerceAtLeast(0.001f))
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(theme.text.copy(alpha = 0.16f))
            )
        }
    }
}

// ---------------------------------------------------------------- scaffold

/**
 * Bada title content ke saath scroll hota hai; thoda scroll karte hi upar ek
 * chhoti sticky bar (title ke saath) dikhne lagti hai. Header sirf padhne ke liye hai,
 * saare actions neeche ya list mein hain.
 */
@Composable
internal fun PageScaffold(
    title: String,
    subtitle: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val theme = LocalTheme.current
    val density = LocalDensity.current
    val scroll = rememberScrollState()
    val collapsePx = with(density) { 64.dp.toPx() }
    val f = (scroll.value / collapsePx).coerceIn(0f, 1f)

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .statusBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(52.dp))
            Column(Modifier.padding(start = 8.dp, top = 40.dp, bottom = 4.dp)) {
                MistText(
                    text = title,
                    style = TextStyle(color = theme.text, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                )
                MistText(
                    text = subtitle,
                    modifier = Modifier.padding(top = 4.dp),
                    style = TextStyle(color = theme.faint, fontSize = 15.sp)
                )
            }
            content()
            Spacer(Modifier.height(150.dp))
        }

        // Sticky compact header.
        Column(
            Modifier
                .fillMaxWidth()
                .background(theme.drawerBg.copy(alpha = f))
                .statusBarsPadding()
        ) {
            Box(Modifier.fillMaxWidth().height(52.dp), contentAlignment = Alignment.Center) {
                MistText(
                    text = title,
                    modifier = Modifier.alpha(f),
                    style = TextStyle(color = theme.text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                )
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(theme.text.copy(alpha = 0.08f * f))
            )
        }
    }
}

/** Thumb zone: Back / Close aur quick action neeche, angootha seedha pahunch sake. */
@Composable
private fun BottomBar(modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    val theme = LocalTheme.current
    val shape = RoundedCornerShape(30.dp)
    Box(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, theme.drawerBg)))
            .navigationBarsPadding()
            .padding(top = 28.dp, bottom = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier
                .clip(shape)
                .background(theme.sheetBg)
                .border(1.dp, theme.text.copy(alpha = 0.1f), shape)
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

@Composable
private fun BarButton(
    label: String,
    onClick: () -> Unit,
    active: Boolean = false,
    icon: @Composable (Color) -> Unit
) {
    val theme = LocalTheme.current
    val tint = if (active) theme.accent else theme.text
    Pressable(onClick = onClick) { pressed ->
        Row(
            Modifier
                .clip(RoundedCornerShape(24.dp))
                .background(if (active) theme.accent.copy(alpha = 0.2f) else Color.Transparent)
                .padding(horizontal = 18.dp, vertical = 12.dp)
                .alpha(if (pressed) 0.5f else 1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            icon(tint)
            Spacer(Modifier.width(8.dp))
            MistText(
                text = label,
                style = TextStyle(color = tint, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            )
        }
    }
}

// ---------------------------------------------------------------- list pieces

@Composable
internal fun GroupLabel(text: String) {
    val theme = LocalTheme.current
    MistText(
        text = text,
        modifier = Modifier.padding(start = 8.dp, top = 26.dp, bottom = 8.dp),
        style = TextStyle(
            color = theme.faint,
            fontSize = 12.sp,
            letterSpacing = 1.5.sp,
            fontWeight = FontWeight.Medium
        )
    )
}

@Composable
internal fun Footer(text: String) {
    val theme = LocalTheme.current
    MistText(
        text = text,
        modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp),
        style = TextStyle(color = theme.faint, fontSize = 13.sp, lineHeight = 18.sp)
    )
}

@Composable
internal fun GroupCard(content: @Composable ColumnScope.() -> Unit) {
    val theme = LocalTheme.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(theme.field),
        content = content
    )
}

@Composable
internal fun RowDivider() {
    val theme = LocalTheme.current
    Box(
        Modifier
            .padding(start = 62.dp)
            .fillMaxWidth()
            .height(1.dp)
            .background(theme.text.copy(alpha = 0.07f))
    )
}

/** Ek option: upar chhota label, beech mein card (chips), neeche hint. */
@Composable
internal fun OptionBlock(title: String, hint: String?, content: @Composable ColumnScope.() -> Unit) {
    GroupLabel(title)
    GroupCard { Column(Modifier.padding(14.dp), content = content) }
    if (hint != null) Footer(hint)
}

@Composable
private fun RowShell(
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit,
    trailing: @Composable RowScope.() -> Unit
) {
    val theme = LocalTheme.current
    Pressable(onClick = onClick, modifier = Modifier.fillMaxWidth()) { pressed ->
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .alpha(if (pressed) 0.55f else 1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(theme.accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) { icon(theme.accent) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                MistText(
                    text = title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = theme.text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                )
                if (subtitle != null) {
                    MistText(
                        text = subtitle,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(color = theme.faint, fontSize = 13.sp, lineHeight = 17.sp)
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
internal fun NavRow(
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    trailing: String? = null,
    showChevron: Boolean = true,
    icon: @Composable (Color) -> Unit
) {
    val theme = LocalTheme.current
    RowShell(title = title, subtitle = subtitle, onClick = onClick, icon = icon) {
        if (trailing != null) {
            MistText(
                text = trailing,
                style = TextStyle(color = theme.dim, fontSize = 14.sp)
            )
            Spacer(Modifier.width(4.dp))
        }
        if (showChevron) {
            SGlyphIcon(SGlyph.CHEVRON, theme.faint, Modifier.size(18.dp))
        }
    }
}

@Composable
internal fun ToggleRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    icon: @Composable (Color) -> Unit
) {
    RowShell(title = title, subtitle = subtitle, onClick = { onChange(!checked) }, icon = icon) {
        MistSwitch(checked)
    }
}

@Composable
private fun MistSwitch(checked: Boolean) {
    val theme = LocalTheme.current
    Box(
        Modifier
            .width(48.dp)
            .height(28.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (checked) theme.accent else theme.text.copy(alpha = 0.16f))
            .padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(if (checked) theme.onAccent else theme.dim)
        )
    }
}

@Composable
internal fun Chips(
    labels: List<String>,
    selected: Int,
    perRow: Int = 3,
    families: List<FontFamily>? = null,
    onSelect: (Int) -> Unit
) {
    val theme = LocalTheme.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.indices.chunked(perRow).forEach { rowIndices ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowIndices.forEach { index ->
                    val on = index == selected
                    Pressable(onClick = { onSelect(index) }, modifier = Modifier.weight(1f)) { pressed ->
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (on) theme.accent else theme.text.copy(alpha = 0.07f))
                                .alpha(if (pressed) 0.6f else 1f),
                            contentAlignment = Alignment.Center
                        ) {
                            MistText(
                                text = labels[index],
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(
                                    color = if (on) theme.onAccent else theme.dim,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFamily = families?.getOrNull(index)
                                )
                            )
                        }
                    }
                }
                repeat(perRow - rowIndices.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
