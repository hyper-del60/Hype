package com.mist.launcher

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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

// ---------------------------------------------------------------- spatial glass primitives

@Composable
private fun isLightTheme(): Boolean = LocalTheme.current.drawerBg.luminance() > 0.5f

/**
 * Clean theme-adaptive specular rim border for both Dark/OLED and Light themes.
 */
@Composable
internal fun spatialRimBrush(active: Boolean = false): Brush {
    val theme = LocalTheme.current
    val light = isLightTheme()
    return when {
        active -> Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = if (light) 0.85f else 0.55f),
                theme.accent.copy(alpha = 0.65f),
                theme.accent.copy(alpha = 0.22f)
            )
        )
        light -> Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.92f),
                Color.Black.copy(alpha = 0.08f),
                Color.Black.copy(alpha = 0.05f)
            )
        )
        else -> Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.26f),
                Color.White.copy(alpha = 0.09f),
                Color.White.copy(alpha = 0.04f)
            )
        )
    }
}

/**
 * Smooth frosted glass surface fill with NO metallic mid-band.
 * Automatically adapts cleanly to Dark/OLED and Light themes.
 */
@Composable
internal fun spatialGlassFill(active: Boolean = false): Brush {
    val theme = LocalTheme.current
    val light = isLightTheme()
    return when {
        active -> Brush.verticalGradient(
            listOf(
                theme.accent.copy(alpha = if (light) 0.24f else 0.30f),
                theme.accent.copy(alpha = if (light) 0.12f else 0.16f)
            )
        )
        light -> Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.84f),
                Color.White.copy(alpha = 0.66f)
            )
        )
        else -> Brush.verticalGradient(
            listOf(
                Color(0xFF1F2731).copy(alpha = 0.72f),
                Color(0xFF12161D).copy(alpha = 0.78f)
            )
        )
    }
}

@Composable
private fun solidGlassSurface(): Color {
    val theme = LocalTheme.current
    return if (isLightTheme()) {
        Color.White.copy(alpha = 0.93f)
    } else {
        theme.sheetBg.copy(alpha = 0.92f)
    }
}

@Composable
private fun Modifier.spatialGlass(
    shape: Shape,
    active: Boolean = false,
    borderWidth: Dp = 1.dp
): Modifier = this
    .clip(shape)
    .background(spatialGlassFill(active))
    .border(borderWidth, spatialRimBrush(active), shape)

/** Soft ambient depth orbs behind the frosted glass panels. */
@Composable
private fun SpatialAmbientBackdrop(modifier: Modifier = Modifier) {
    val theme = LocalTheme.current
    val light = isLightTheme()
    val isMonoAccent = (theme.accent.red - theme.accent.green).let { it * it } < 0.01f &&
        (theme.accent.green - theme.accent.blue).let { it * it } < 0.01f
    val primaryGlow = if (isMonoAccent) Color(0xFF2CB5C0) else theme.accent
    val secondaryGlow = if (isMonoAccent) Color(0xFF6B5CE7) else theme.accent

    Box(modifier.fillMaxSize().background(theme.drawerBg)) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primaryGlow.copy(alpha = if (light) 0.14f else 0.22f), Color.Transparent),
                    center = Offset(size.width * 0.15f, size.height * 0.14f),
                    radius = size.width * 0.85f
                ),
                radius = size.width * 0.85f,
                center = Offset(size.width * 0.15f, size.height * 0.14f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(secondaryGlow.copy(alpha = if (light) 0.10f else 0.16f), Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.45f),
                    radius = size.width * 0.78f
                ),
                radius = size.width * 0.78f,
                center = Offset(size.width * 0.88f, size.height * 0.45f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primaryGlow.copy(alpha = if (light) 0.10f else 0.14f), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.92f),
                    radius = size.width * 0.88f
                ),
                radius = size.width * 0.88f,
                center = Offset(size.width * 0.5f, size.height * 0.92f)
            )
        }
    }
}

// ---------------------------------------------------------------- root screen

@Composable
fun SettingsScreen(state: LauncherState) {
    val page = state.settingsPage
    val light = isLightTheme()

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        SpatialAmbientBackdrop()

        AnimatedContent(
            targetState = page,
            transitionSpec = {
                if (targetState != null) {
                    (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 6 }) togetherWith
                        (fadeOut(tween(150)) + slideOutHorizontally(tween(220)) { -it / 6 })
                } else {
                    (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { -it / 6 }) togetherWith
                        (fadeOut(tween(150)) + slideOutHorizontally(tween(220)) { it / 6 })
                }
            },
            label = "spatial-settings-page"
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
                    SGlyphIcon(SGlyph.CLOSE, tint, Modifier.size(18.dp))
                }
                Box(
                    Modifier
                        .width(1.dp)
                        .height(22.dp)
                        .background(if (light) Color.Black.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.18f))
                )
                BarButton(
                    label = if (state.focusMode) "Focus on" else "Focus",
                    onClick = { state.updateFocusMode(!state.focusMode) },
                    active = state.focusMode
                ) { tint ->
                    GlyphIcon(Glyph.FOCUS, tint, Modifier.size(18.dp))
                }
            } else {
                BarButton(
                    label = "Back",
                    onClick = {
                        state.settingsPage = if (page.startsWith("widget:")) "widgets" else null
                    }
                ) { tint ->
                    SGlyphIcon(SGlyph.BACK, tint, Modifier.size(18.dp))
                }
            }
        }
    }
}

// ---------------------------------------------------------------- spatial hub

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
        (if (ex.schedOn) " \u00B7 ${fmtTime(ex.schedStart)}–${fmtTime(ex.schedEnd)}" else "")

    PageScaffold(title = "Settings", subtitle = "${theme.name} \u00B7 $fontName") {
        PresetCard(state)

        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SpatialQuickTile(
                modifier = Modifier.weight(1f),
                title = "Focus Mode",
                value = if (state.focusMode) "Active" else "Off",
                active = state.focusMode,
                onClick = { state.updateFocusMode(!state.focusMode) }
            ) { tint -> GlyphIcon(Glyph.FOCUS, tint, Modifier.size(20.dp)) }
            SpatialQuickTile(
                modifier = Modifier.weight(1f),
                title = "On / Off",
                value = "Controls",
                active = false,
                onClick = { state.settingsPage = "switches" }
            ) { tint -> SGlyphIcon(SGlyph.SLIDERS, tint, Modifier.size(20.dp)) }
        }

        GroupLabel("SPACES")
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SpatialBentoTile(
                    modifier = Modifier.weight(1f),
                    title = "Appearance",
                    subtitle = "${theme.name} \u00B7 $lookName",
                    onClick = { state.settingsPage = "appearance" }
                ) { tint -> SGlyphIcon(SGlyph.PALETTE, tint, Modifier.size(20.dp)) }
                SpatialBentoTile(
                    modifier = Modifier.weight(1f),
                    title = "Home screen",
                    subtitle = "${ClockLabels.getOrElse(state.clockStyle) { "" }} clock",
                    onClick = { state.settingsPage = "home" }
                ) { tint -> SGlyphIcon(SGlyph.HOME, tint, Modifier.size(20.dp)) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SpatialBentoTile(
                    modifier = Modifier.weight(1f),
                    title = "Icon & size",
                    subtitle = "${pctOf(state.iconScale)} \u00B7 ${pctOf(state.drawerIconScale)}",
                    onClick = { state.settingsPage = "size" }
                ) { tint -> SGlyphIcon(SGlyph.APPS, tint, Modifier.size(20.dp)) }
                SpatialBentoTile(
                    modifier = Modifier.weight(1f),
                    title = "Folder tiles",
                    subtitle = if (state.tilesOn) {
                        "${TileShapeLabels.getOrElse(state.tileShape) { "" }} \u00B7 ${pctOf(state.tileScale)}"
                    } else {
                        "Glass off"
                    },
                    onClick = { state.settingsPage = "tiles" }
                ) { tint -> SGlyphIcon(SGlyph.GRID, tint, Modifier.size(20.dp)) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SpatialBentoTile(
                    modifier = Modifier.weight(1f),
                    title = "Widgets",
                    subtitle = if (state.widgets.activeCount == 0) {
                        "Add floating"
                    } else {
                        "${state.widgets.activeCount} active"
                    },
                    onClick = { state.settingsPage = "widgets" }
                ) { tint -> SGlyphIcon(SGlyph.SPARK, tint, Modifier.size(20.dp)) }
                SpatialBentoTile(
                    modifier = Modifier.weight(1f),
                    title = "Gestures",
                    subtitle = if (ex.doubleTapReady) "Double-tap on" else "Double-tap lock",
                    onClick = { state.settingsPage = "gestures" }
                ) { tint -> GlyphIcon(Glyph.SETTINGS, tint, Modifier.size(20.dp)) }
            }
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

        GroupLabel("WELLBEING & ALERTS")
        GroupCard {
            NavRow(
                title = "Focus",
                subtitle = focusSummary,
                trailing = if (state.focusMode) "On" else "Off",
                onClick = { state.settingsPage = "focus" }
            ) { tint -> GlyphIcon(Glyph.FOCUS, tint, Modifier.size(20.dp)) }
            RowDivider()
            NavRow(
                title = "Usage limits",
                subtitle = "Daily limit, per-app limits, this week",
                trailing = LimitLabels[limitIndex],
                onClick = { state.settingsPage = "usage" }
            ) { tint -> SGlyphIcon(SGlyph.HOURGLASS, tint, Modifier.size(20.dp)) }
            RowDivider()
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
            ) { tint -> SGlyphIcon(SGlyph.SHIELD, tint, Modifier.size(20.dp)) }
        }
    }
}

@Composable
private fun SpatialQuickTile(
    modifier: Modifier = Modifier,
    title: String,
    value: String,
    active: Boolean,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit
) {
    val theme = LocalTheme.current
    val light = isLightTheme()
    val shape = RoundedCornerShape(24.dp)
    val tint = if (active) theme.accent else theme.text

    Pressable(onClick = onClick, modifier = modifier) { pressed ->
        val s = if (pressed) 0.96f else 1f
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .graphicsLayer { scaleX = s; scaleY = s }
                .spatialGlass(shape = shape, active = active, borderWidth = 1.dp)
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .alpha(if (pressed) 0.85f else 1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(
                                theme.accent.copy(alpha = if (active) 0.38f else 0.20f),
                                theme.accent.copy(alpha = 0.05f)
                            )
                        )
                    )
                    .border(
                        1.dp,
                        if (light) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.22f),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) { icon(if (active && !light) theme.text else theme.accent) }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                MistText(
                    text = title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = tint, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                )
                MistText(
                    text = value,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = if (active) theme.text.copy(alpha = 0.8f) else theme.faint, fontSize = 12.sp)
                )
            }
        }
    }
}

@Composable
private fun SpatialBentoTile(
    modifier: Modifier = Modifier,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit
) {
    val theme = LocalTheme.current
    val light = isLightTheme()
    val shape = RoundedCornerShape(26.dp)

    Pressable(onClick = onClick, modifier = modifier) { pressed ->
        val s = if (pressed) 0.96f else 1f
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 114.dp)
                .graphicsLayer { scaleX = s; scaleY = s }
                .spatialGlass(shape = shape, active = false, borderWidth = 1.dp)
                .padding(14.dp)
                .alpha(if (pressed) 0.85f else 1f),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(theme.accent.copy(alpha = 0.22f), theme.accent.copy(alpha = 0.05f))
                            )
                        )
                        .border(
                            1.dp,
                            if (light) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.22f),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) { icon(theme.accent) }
                Box(
                    Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(if (light) Color.Black.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.08f))
                        .border(
                            1.dp,
                            if (light) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.14f),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    SGlyphIcon(SGlyph.CHEVRON, theme.text.copy(alpha = 0.65f), Modifier.size(13.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
            Column {
                MistText(
                    text = title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = theme.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                )
                MistText(
                    text = subtitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                    style = TextStyle(color = theme.faint, fontSize = 12.sp)
                )
            }
        }
    }
}

// ---------------------------------------------------------------- pages

@Composable
private fun AppearancePage(state: LauncherState) {
    val context = LocalContext.current
    val fontNames = remember { MistFonts.map { it.name } }
    val fontFamilies = remember { MistFonts.map { loadFontFamily(context, it) } }

    PageScaffold(title = "Appearance", subtitle = "Theme, icons and font") {
        SpatialHomeBlock(state)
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
            Chips(listOf("Icon + name", "Names", "Icon grid", "Spatial UI", "Free 2D Canvas"), state.drawerStyle, perRow = 2) {
                state.updateDrawerStyle(it)
                // Spatial UI setup A-Z wave rail ke saath aata hai.
                if (it == DRAWER_SPATIAL) state.updateRailDrawer(true)
            }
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

internal fun snap(v: Float): Float = (v * 20f).roundToInt() / 20f

@Composable
private fun HomeSizePreview(state: LauncherState) {
    val theme = LocalTheme.current
    val sample = state.drawerApps.take(3)
    GroupCard {
        CompositionLocalProvider(LocalIconScale provides state.iconScale) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 20.dp),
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
            ) { tint -> SGlyphIcon(SGlyph.GRID, tint, Modifier.size(20.dp)) }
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

/** Spatial glass rail slider with luminous progress track and floating pearl thumb. */
@Composable
internal fun SizeSlider(value: Float, min: Float, max: Float, onChange: (Float) -> Unit) {
    val theme = LocalTheme.current
    val light = isLightTheme()
    val frac = ((value - min) / (max - min)).coerceIn(0f, 1f)
    Box(
        Modifier
            .fillMaxWidth()
            .height(46.dp)
            .pointerInput(min, max) {
                detectTapGestures { pos ->
                    val pad = 14.dp.toPx()
                    val f = ((pos.x - pad) / (size.width - 2f * pad)).coerceIn(0f, 1f)
                    onChange(min + (max - min) * f)
                }
            }
            .pointerInput(min, max) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val pad = 14.dp.toPx()
                    val f = ((change.position.x - pad) / (size.width - 2f * pad)).coerceIn(0f, 1f)
                    onChange(min + (max - min) * f)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(CircleShape)
                .background(if (light) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.10f))
                .border(
                    1.dp,
                    if (light) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.14f),
                    CircleShape
                )
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            repeat(5) {
                Box(
                    Modifier
                        .size(3.dp)
                        .clip(CircleShape)
                        .background(if (light) Color.Black.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.25f))
                )
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .weight(frac.coerceAtLeast(0.001f))
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(
                            listOf(theme.accent.copy(alpha = 0.7f), theme.accent)
                        )
                    )
            )
            Box(
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(theme.accent.copy(alpha = 0.22f))
                    .border(1.dp, Color.White.copy(alpha = 0.65f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(Color.White, theme.accent)
                            )
                        )
                )
            }
            Box(
                Modifier
                    .weight((1f - frac).coerceAtLeast(0.001f))
                    .height(8.dp)
            )
        }
    }
}

// ---------------------------------------------------------------- spatial scaffold

@Composable
internal fun PageScaffold(
    title: String,
    subtitle: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val theme = LocalTheme.current
    val light = isLightTheme()
    val density = LocalDensity.current
    val scroll = rememberScrollState()
    val collapsePx = with(density) { 58.dp.toPx() }
    val f = (scroll.value / collapsePx).coerceIn(0f, 1f)

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .statusBarsPadding()
                .padding(horizontal = 18.dp)
        ) {
            Spacer(Modifier.height(50.dp))
            Column(Modifier.padding(start = 4.dp, top = 16.dp, bottom = 14.dp)) {
                Row(
                    Modifier
                        .clip(CircleShape)
                        .background(if (light) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.09f))
                        .border(
                            1.dp,
                            if (light) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.16f),
                            CircleShape
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(theme.accent)
                    )
                    Spacer(Modifier.width(7.dp))
                    MistText(
                        text = subtitle.uppercase(),
                        style = TextStyle(
                            color = theme.text.copy(alpha = 0.72f),
                            fontSize = 10.5.sp,
                            letterSpacing = 1.3.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
                Spacer(Modifier.height(8.dp))
                MistText(
                    text = title,
                    style = TextStyle(
                        color = theme.text,
                        fontSize = 34.sp,
                        letterSpacing = (-0.6).sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
            content()
            Spacer(Modifier.height(145.dp))
        }

        // Solid-fade sticky header backing so scrolling cards never bleed under the title
        if (f > 0.01f) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                theme.drawerBg.copy(alpha = 0.96f * f),
                                theme.drawerBg.copy(alpha = 0.90f * f),
                                Color.Transparent
                            )
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 6.dp)
                    .alpha(f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(CircleShape)
                        .background(solidGlassSurface())
                        .border(1.dp, spatialRimBrush(active = false), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    MistText(
                        text = title,
                        style = TextStyle(
                            color = theme.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

/** Floating visionOS-style glass ornament capsule with dense frosted backing. */
@Composable
private fun BottomBar(modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    val theme = LocalTheme.current
    Box(
        modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.Transparent,
                        theme.drawerBg.copy(alpha = 0.72f),
                        theme.drawerBg.copy(alpha = 0.94f)
                    )
                )
            )
            .navigationBarsPadding()
            .padding(top = 24.dp, bottom = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier
                .clip(CircleShape)
                .background(solidGlassSurface())
                .border(1.dp, spatialRimBrush(active = false), CircleShape)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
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
    val light = isLightTheme()
    val tint = theme.text
    val bg by animateColorAsState(
        targetValue = if (active) theme.accent.copy(alpha = 0.28f) else Color.Transparent,
        animationSpec = tween(180),
        label = "spatial-bar-btn-bg"
    )
    Pressable(onClick = onClick) { pressed ->
        val s = if (pressed) 0.94f else 1f
        Row(
            Modifier
                .graphicsLayer { scaleX = s; scaleY = s }
                .clip(CircleShape)
                .background(bg)
                .border(
                    1.dp,
                    if (active) theme.accent.copy(alpha = 0.55f) else Color.Transparent,
                    CircleShape
                )
                .padding(horizontal = 20.dp, vertical = 11.dp)
                .alpha(if (pressed) 0.72f else 1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            icon(if (active && !light) theme.accent else tint)
            Spacer(Modifier.width(8.dp))
            MistText(
                text = label,
                style = TextStyle(color = tint, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            )
        }
    }
}

// ---------------------------------------------------------------- spatial list pieces

@Composable
internal fun GroupLabel(text: String) {
    val theme = LocalTheme.current
    MistText(
        text = text,
        modifier = Modifier.padding(start = 10.dp, top = 22.dp, bottom = 8.dp),
        style = TextStyle(
            color = theme.faint,
            fontSize = 11.sp,
            letterSpacing = 1.8.sp,
            fontWeight = FontWeight.SemiBold
        )
    )
}

@Composable
internal fun Footer(text: String) {
    val theme = LocalTheme.current
    MistText(
        text = text,
        modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 7.dp),
        style = TextStyle(color = theme.faint, fontSize = 12.5.sp, lineHeight = 17.sp)
    )
}

@Composable
internal fun GroupCard(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .spatialGlass(shape = shape, active = false, borderWidth = 1.dp),
        content = content
    )
}

@Composable
internal fun RowDivider() {
    val light = isLightTheme()
    Box(
        Modifier
            .padding(start = 66.dp, end = 16.dp)
            .fillMaxWidth()
            .height(1.dp)
            .background(if (light) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.08f))
    )
}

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
    val light = isLightTheme()
    Pressable(onClick = onClick, modifier = Modifier.fillMaxWidth()) { pressed ->
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 62.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .alpha(if (pressed) 0.65f else 1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(theme.accent.copy(alpha = 0.22f), theme.accent.copy(alpha = 0.05f))
                        )
                    )
                    .border(
                        1.dp,
                        if (light) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.20f),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) { icon(theme.accent) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                MistText(
                    text = title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = theme.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                )
                if (subtitle != null) {
                    MistText(
                        text = subtitle,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(color = theme.faint, fontSize = 12.5.sp, lineHeight = 16.sp)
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
    val light = isLightTheme()
    RowShell(title = title, subtitle = subtitle, onClick = onClick, icon = icon) {
        if (trailing != null) {
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(if (light) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.10f))
                    .border(
                        1.dp,
                        if (light) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.16f),
                        CircleShape
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                MistText(
                    text = trailing,
                    style = TextStyle(color = theme.text.copy(alpha = 0.85f), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                )
            }
            Spacer(Modifier.width(6.dp))
        }
        if (showChevron) {
            Box(
                Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(if (light) Color.Black.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.06f)),
                contentAlignment = Alignment.Center
            ) {
                SGlyphIcon(SGlyph.CHEVRON, theme.faint, Modifier.size(13.dp))
            }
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
    val light = isLightTheme()
    val trackColor by animateColorAsState(
        targetValue = when {
            checked -> theme.accent
            light -> Color.Black.copy(alpha = 0.14f)
            else -> Color.White.copy(alpha = 0.16f)
        },
        animationSpec = tween(180),
        label = "spatial-switch-track"
    )
    Box(
        Modifier
            .width(50.dp)
            .height(29.dp)
            .clip(CircleShape)
            .background(trackColor)
            .border(
                1.dp,
                when {
                    checked -> theme.accent.copy(alpha = 0.55f)
                    light -> Color.Black.copy(alpha = 0.08f)
                    else -> Color.White.copy(alpha = 0.20f)
                },
                CircleShape
            )
            .padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            Modifier
                .size(23.dp)
                .clip(CircleShape)
                .background(if (checked) theme.onAccent else Color.White)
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
    val light = isLightTheme()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.indices.chunked(perRow).forEach { rowIndices ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowIndices.forEach { index ->
                    val on = index == selected
                    val shape = CircleShape
                    Pressable(onClick = { onSelect(index) }, modifier = Modifier.weight(1f)) { pressed ->
                        val s = if (pressed) 0.95f else 1f
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .graphicsLayer { scaleX = s; scaleY = s }
                                .clip(shape)
                                .background(
                                    when {
                                        on -> theme.accent
                                        light -> Color.Black.copy(alpha = 0.05f)
                                        else -> Color.White.copy(alpha = 0.08f)
                                    }
                                )
                                .border(
                                    1.dp,
                                    when {
                                        on -> theme.accent
                                        light -> Color.Black.copy(alpha = 0.08f)
                                        else -> Color.White.copy(alpha = 0.14f)
                                    },
                                    shape
                                )
                                .alpha(if (pressed) 0.8f else 1f),
                            contentAlignment = Alignment.Center
                        ) {
                            MistText(
                                text = labels[index],
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(
                                    color = if (on) theme.onAccent else theme.text.copy(alpha = 0.85f),
                                    fontSize = 13.5.sp,
                                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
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

@Composable
private fun SpatialHomeBlock(state: LauncherState) {
    var mode by remember { mutableStateOf(state.spatialHome) }
    var depth by remember { mutableStateOf(state.spatialDepth) }
    var icons by remember { mutableStateOf(state.spatialIcons) }
    var gyro by remember { mutableStateOf(state.spatialGyro) }
    var withDrawer by remember { mutableStateOf(state.spatialDrawer) }
    var buttons by remember { mutableStateOf(state.spatialButtons) }
    val depths = listOf(0f, 0.5f, 1f)
    OptionBlock("HOME LAYOUT", "Turant lagta hai, Apply ki zaroorat nahi.") {
        Chips(listOf("Home + App drawer", "Only Home screen"), if (state.homeOnly) 1 else 0, perRow = 1) {
            state.updateHomeOnly(it == 1)
        }
    }
    OptionBlock("SEARCH STYLE", "Swipe down aur Search button wala search. Turant lagta hai.") {
        Chips(listOf("Purana", "Free 2D Canvas"), if (state.canvasSearch) 1 else 0, perRow = 2) {
            state.updateCanvasSearch(it == 1)
        }
    }
    OptionBlock("SPATIAL HOME", "Chuniye, phir Apply dabaiye.") {
        Chips(listOf("Off", "Hybrid (Paged + V)", "Free 2D Canvas"), mode, perRow = 1) { mode = it }
    }
    OptionBlock("SPATIAL ICONS", "Spatial home aur drawer mein.") {
        Chips(listOf("Icons ON", "Icons OFF"), if (icons) 0 else 1, perRow = 2) { icons = it == 0 }
    }
    OptionBlock("DEPTH", "2.5D gehrai.") {
        Chips(listOf("Low", "Medium", "High"), depths.indexOf(depth), perRow = 3) { depth = depths[it] }
    }
    OptionBlock("GYRO TILT", "Phone jhukane par home 3D mein hilega.") {
        Chips(listOf("Gyro ON", "Gyro OFF"), if (gyro) 0 else 1, perRow = 2) { gyro = it == 0 }
    }
    listOf("APPS BUTTON", "SEARCH BUTTON", "SETTINGS BUTTON", "SWIPE UP / DOWN", "DOUBLE-TAP LOCK").forEachIndexed { i, name ->
        val bit = 1 shl i
        OptionBlock(name, if (i < 2) "Sirf Free 2D Canvas home par." else if (i == 3) "Sirf Hybrid home par." else "Dono modes mein.") {
            Chips(listOf("ON", "OFF"), if ((buttons and bit) != 0) 0 else 1, perRow = 2) {
                buttons = if (it == 0) buttons or bit else buttons and bit.inv()
            }
        }
    }
    OptionBlock("THEME KAHAN LAGE", "Sirf Home: drawer ka purana style rahega.") {
        Chips(listOf("Home + Drawer theme", "Sirf Home theme"), if (withDrawer) 0 else 1, perRow = 1) { withDrawer = it == 0 }
    }
    OptionBlock("APPLY", null) {
        Chips(listOf("Apply"), 0, perRow = 1) { state.applySpatial(mode, depth, icons, gyro, withDrawer, buttons) }
    }
}
