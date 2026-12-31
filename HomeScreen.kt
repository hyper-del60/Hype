package com.mist.launcher

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun HomeScreen(state: LauncherState, onLaunch: (AppEntry) -> Unit) {
    val letters = state.drawerLetters
    val moving = state.clockMoveMode || state.homeMoveMode || state.widgets.moveMode
    // A-Z wave rail: Settings > Home screen se on/off. Kuch bhi move karte waqt chhup jaata hai.
    val railOn = state.railHome && letters.size > 1
    val showRail = railOn && !moving
    // Clock default jagah par hai to column mein rehta hai, warna upar se tairta hai.
    val clockFloating = state.clockCustom || state.clockMoveMode
    val scale = LocalDensity.current.density

    // Column mein bethe apps ki jagah (root px): move mode shuru hote hi unhe wahin tairne dete hain.
    val measured = remember { HashMap<String, Offset>() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    // Notification ka khula hua block (column aur tairte apps dono ke liye ek hi).
    var expandedKey by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state.homeMoveMode) {
        if (state.homeMoveMode) {
            val seed = HashMap<String, Pair<Float, Float>>()
            state.homePinned.forEach { app ->
                val at = measured[app.key]
                if (at != null && app.key !in state.appPos) {
                    seed[app.key] = ((at.x - origin.x) / scale) to ((at.y - origin.y) / scale)
                }
            }
            state.seedAppPos(seed)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot() }
    ) {
        HomeContent(
            state = state,
            onLaunch = onLaunch,
            railVisible = railOn,
            clockInColumn = !clockFloating,
            measured = measured,
            expandedKey = expandedKey,
            onExpand = { expandedKey = it }
        )

        // Right edge par A-Z wave rail: chhuo to drawer us letter par khulta hai.
        if (showRail) {
            AlphabetScroller(
                letters = letters,
                touchY = state.railTouchY,
                onTouchY = { state.railTouchY = it },
                onLetter = { ch ->
                    state.scrubLetter = ch
                    if (!state.drawerOpen) state.openDrawer()
                },
                onRelease = { state.scrubLetter = null },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .statusBarsPadding()
                    .fillMaxHeight()
                    .padding(bottom = 124.dp)
                    .width(52.dp)
            )
        }

        if (clockFloating && state.sw.on("clock")) {
            FloatingClock(state)
        }

        if (state.sw.on("apps")) FloatingApps(
            state = state,
            onLaunch = onLaunch,
            expandedKey = expandedKey,
            onExpand = { expandedKey = it }
        )

        HomeWidgets(state)

        if (moving) {
            MoveBar(state, Modifier.align(Alignment.BottomCenter))
        }
    }
}

private fun nameSizeFor(level: Int): Int = when (level) {
    0 -> 24
    2 -> 34
    else -> 28
}

private fun iconNameSizeFor(level: Int): Int = when (level) {
    0 -> 17
    2 -> 24
    else -> 20
}

/**
 * Jin pinned apps ki jagah badli gayi hai wo yahan screen par tairte hain (move mode mein ungli se khiskao).
 * Jagah dp mein save hoti hai aur screen ke andar hi rehti hai.
 */
@Composable
private fun FloatingApps(
    state: LauncherState,
    onLaunch: (AppEntry) -> Unit,
    expandedKey: String?,
    onExpand: (String?) -> Unit
) {
    val moving = state.homeMoveMode
    val apps = state.homePinned.filter { it.key in state.appPos }
    if (apps.isEmpty() && !moving) return

    val density = LocalDensity.current
    val scale = density.density
    val theme = LocalTheme.current
    val look = LocalIconStyle.current.look
    val notifs = NotificationStore.byPackage
    val homeStyle = state.homeStyle
    val nameSize = (nameSizeFor(state.textSizeLevel) * state.textScale).roundToInt()
    val iconNameSize = (iconNameSizeFor(state.textSizeLevel) * state.textScale).roundToInt()
    val notifIndent: Dp = if (homeStyle == LauncherState.HOME_ICON_SIDE && look != LOOK_TEXT) (46f * state.iconScale + 18f).dp else 0.dp

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val maxW = constraints.maxWidth
        val maxH = constraints.maxHeight

        if (moving) {
            // Peeche ki cheezein touch na len; halka parda taaki move mode samajh aaye.
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.38f))
                    .pointerInput(Unit) { detectTapGestures { } }
            )
        }

        apps.forEach { app ->
            key(app.key) {
                var size by remember { mutableStateOf(IntSize.Zero) }
                val limitX = (maxW - size.width).coerceAtLeast(0).toFloat()
                val limitY = (maxH - size.height).coerceAtLeast(0).toFloat()
                val at = state.appPos[app.key] ?: (0f to 0f)
                val px = (at.first * scale).coerceIn(0f, limitX)
                val py = (at.second * scale).coerceIn(0f, limitY)

                Column(
                    modifier = Modifier
                        .offset { IntOffset(px.roundToInt(), py.roundToInt()) }
                        .onSizeChanged { size = it }
                        .widthIn(max = 260.dp)
                ) {
                    Box(
                        modifier = Modifier.then(
                            if (moving) {
                                Modifier.border(1.5.dp, theme.accent, RoundedCornerShape(16.dp))
                            } else {
                                Modifier
                            }
                        )
                    ) {
                        HomeEntry(
                            app = app,
                            homeStyle = homeStyle,
                            nameSize = nameSize,
                            iconNameSize = iconNameSize,
                            onClick = { if (!moving) onLaunch(app) },
                            onLongClick = { if (!moving) state.sheetApp = app }
                        )
                        if (moving) {
                            // Upar ki parat: ungli se khiskane ke liye (neeche ke tap / long-press ko dhak leti hai).
                            Box(
                                Modifier
                                    .matchParentSize()
                                    .pointerInput(app.key, maxW, maxH, size) {
                                        detectDragGestures(
                                            onDragEnd = { state.saveAppPos() },
                                            onDragCancel = { state.saveAppPos() }
                                        ) { change, amount ->
                                            change.consume()
                                            val now = state.appPos[app.key] ?: (0f to 0f)
                                            state.moveApp(
                                                app.key,
                                                (now.first * scale + amount.x).coerceIn(0f, limitX) / scale,
                                                (now.second * scale + amount.y).coerceIn(0f, limitY) / scale
                                            )
                                        }
                                    }
                            )
                        }
                    }
                    if (!moving && !state.focusMode) {
                        val list = notifs[app.packageName].orEmpty()
                        val latest = list.firstOrNull()
                        if (latest != null) {
                            NotifBlock(
                                item = latest,
                                extra = list.size - 1,
                                indent = notifIndent,
                                expanded = expandedKey == latest.key,
                                onToggle = { onExpand(if (expandedKey == latest.key) null else latest.key) },
                                onDone = { onExpand(null) }
                            )
                        }
                    }
                }
            }
        }
    }
}

// Clock ki default jagah (dp): column wale clock (start 32, top 40) se milti hai, 10dp padding hata kar.
private const val CLOCK_DEF_X = 22f
private const val CLOCK_DEF_Y = 30f

/** Floating clock ki chaudai: kuch clocks width bharte hain, unhe yahan fixed width chahiye. */
private fun clockWidth(style: Int): Modifier = when (style) {
    LauncherState.CLOCK_CARD -> Modifier.width(320.dp)
    LauncherState.CLOCK_RING -> Modifier.width(290.dp)
    LauncherState.CLOCK_TYPO -> Modifier.width(IntrinsicSize.Max)
    else -> Modifier
}

/**
 * Clock jab default jagah par nahi hota (ya move mode mein), tab ye use screen par kahin bhi rakhta hai.
 * Move mode mein ungli se khiskao; jagah dp mein save hoti hai aur screen ke andar hi rehti hai.
 */
@Composable
private fun FloatingClock(state: LauncherState) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val theme = LocalTheme.current
    val moving = state.clockMoveMode
    val topInsetDp = with(density) { WindowInsets.statusBars.getTop(density).toDp().value }
    val scale = density.density
    var size by remember { mutableStateOf(IntSize.Zero) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val maxW = constraints.maxWidth
        val maxH = constraints.maxHeight
        val limitX = (maxW - size.width).coerceAtLeast(0).toFloat()
        val limitY = (maxH - size.height).coerceAtLeast(0).toFloat()

        // Abhi ki jagah px mein (screen ke andar clamp).
        fun nowX(): Float =
            ((if (state.clockX >= 0f) state.clockX else CLOCK_DEF_X) * scale).coerceIn(0f, limitX)

        fun nowY(): Float =
            ((if (state.clockY >= 0f) state.clockY else topInsetDp + CLOCK_DEF_Y) * scale).coerceIn(0f, limitY)

        if (moving) {
            // Peeche ki cheezein touch na len; halka parda taaki move mode samajh aaye.
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.38f))
                    .pointerInput(Unit) { detectTapGestures { } }
            )
        }

        Pressable(
            onClick = { if (!moving) Actions.openClock(context) },
            onLongClick = if (moving) null else ({ state.startClockMove() }),
            modifier = Modifier
                .offset { IntOffset(nowX().roundToInt(), nowY().roundToInt()) }
                .onSizeChanged { size = it }
                .then(clockWidth(state.clockStyle))
                .then(
                    if (moving) {
                        Modifier.pointerInput(maxW, maxH, size) {
                            detectDragGestures(
                                onDragEnd = { state.saveClock() },
                                onDragCancel = { state.saveClock() }
                            ) { change, amount ->
                                change.consume()
                                state.moveClock(
                                    (nowX() + amount.x).coerceIn(0f, limitX) / scale,
                                    (nowY() + amount.y).coerceIn(0f, limitY) / scale
                                )
                            }
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
            Box(
                Modifier
                    .then(
                        if (moving) {
                            Modifier.border(1.5.dp, theme.accent, RoundedCornerShape(20.dp))
                        } else {
                            Modifier
                        }
                    )
                    .padding(10.dp)
            ) {
                ClockBlock(style = state.clockStyle)
            }
        }
    }
}

/** Move mode ke neeche ka hint + Reset / Done (thumb ke paas). */
@Composable
private fun MoveBar(state: LauncherState, modifier: Modifier) {
    Column(
        modifier = modifier
            .navigationBarsPadding()
            .padding(bottom = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        MistText(
            text = when {
                state.homeMoveMode -> "Drag the apps anywhere"
                state.widgets.moveMode -> "Drag the widgets anywhere"
                else -> "Drag the clock anywhere"
            },
            style = TextStyle(
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MoveButton(label = "Reset", filled = false) {
                when {
                    state.homeMoveMode -> state.resetAppPos()
                    state.widgets.moveMode -> state.resetWidgetPositions()
                    else -> state.resetClock()
                }
            }
            MoveButton(label = "Done", filled = true) {
                when {
                    state.homeMoveMode -> state.endHomeMove()
                    state.widgets.moveMode -> state.endWidgetMove()
                    else -> state.endClockMove()
                }
            }
        }
    }
}

@Composable
private fun MoveButton(label: String, filled: Boolean, onClick: () -> Unit) {
    val theme = LocalTheme.current
    Pressable(onClick = onClick) { pressed ->
        MistText(
            text = label,
            modifier = Modifier
                .clip(RoundedCornerShape(26.dp))
                .background(if (filled) theme.accent else theme.sheetBg)
                .padding(horizontal = 30.dp, vertical = 13.dp)
                .alpha(if (pressed) 0.6f else 1f),
            style = TextStyle(
                color = if (filled) theme.onAccent else theme.text,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
        )
    }
}

@Composable
private fun HomeContent(
    state: LauncherState,
    onLaunch: (AppEntry) -> Unit,
    railVisible: Boolean,
    clockInColumn: Boolean,
    measured: MutableMap<String, Offset>,
    expandedKey: String?,
    onExpand: (String?) -> Unit
) {
    val theme = LocalTheme.current
    val context = LocalContext.current
    val look = LocalIconStyle.current.look
    val pinned = state.homePinned
    // Jin apps ki jagah badli hai wo FloatingApps mein tairte hain, baaki list mein.
    val flowing = pinned.filter { it.key !in state.appPos }
    val notifs = NotificationStore.byPackage
    val showMusic = state.plugAndPlay && state.headphones && state.musicApps.isNotEmpty()
    val homeStyle = state.homeStyle
    val iconMode = homeStyle != LauncherState.HOME_NAMES
    val stacked = homeStyle == LauncherState.HOME_ICON_ABOVE
    // Icon wale home par apps ko left edge ke paas rakhna (Apps position = Left).
    val leftAlign = iconMode && state.homeAlign == LauncherState.HOME_ALIGN_LEFT
    val scroll = rememberScrollState()

    // Wallpaper dim: dark themes par kala, Ink (bright wallpaper) par safed parda.
    val dimAlpha = when (state.dimLevel) {
        1 -> 0.18f
        2 -> 0.38f
        else -> 0f
    }
    val dimColor = (if (theme.darkIcons) Color.White else Color.Black).copy(alpha = dimAlpha)
    val nameSize = (nameSizeFor(state.textSizeLevel) * state.textScale).roundToInt()
    val iconNameSize = (iconNameSizeFor(state.textSizeLevel) * state.textScale).roundToInt()

    // Notification ko app ke text ke neeche align karne ke liye (icon + gap ke baad).
    val notifIndent: Dp = if (homeStyle == LauncherState.HOME_ICON_SIDE && look != LOOK_TEXT) (46f * state.iconScale + 18f).dp else 0.dp

    // Reply box khulne par list ko neeche tak scroll karo (keyboard ke upar dikhe).
    LaunchedEffect(expandedKey) {
        if (expandedKey != null) {
            delay(350)
            scroll.animateScrollTo(scroll.maxValue)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(dimColor)
            .background(
                Brush.verticalGradient(
                    if (state.sw.on("shade")) listOf(theme.scrimTop, Color.Transparent, theme.scrimBottom)
                    else listOf(Color.Transparent, Color.Transparent)
                )
            )
            .pointerInput(Unit) {
                var dx = 0f
                var dy = 0f
                val threshold = 72.dp.toPx()
                detectDragGestures(
                    onDragStart = {
                        dx = 0f
                        dy = 0f
                    },
                    onDragEnd = {
                        if (state.clockMoveMode || state.homeMoveMode || state.widgets.moveMode || Zen.multiRecent()) {
                            // Kuch khiskate waqt (ya do ungli swipe ke baad) swipe gestures band.
                        } else if (abs(dy) > abs(dx)) {
                            if (dy < -threshold && state.sw.on("up")) {
                                state.openDrawer()
                            } else if (dy > threshold && state.sw.on("down")) {
                                if (state.swipeDownSearch) {
                                    state.openSearch()
                                } else {
                                    Actions.expandNotifications(context)
                                }
                            }
                        } else if (dx > threshold && state.sw.on("right")) {
                            state.openFolders()
                        } else if (dx < -threshold && state.homeOnly) {
                            state.openDrawer()
                        }
                    },
                    onDrag = { _, amount ->
                        dx += amount.x
                        dy += amount.y
                    }
                )
            }
            // Safety: swipe up band ho to khali jagah dabaye rakhne se switches khulte hain.
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        // Khali jagah par double-tap = screen lock (Settings > Gestures).
                        if (!state.clockMoveMode && !state.homeMoveMode && !state.widgets.moveMode) {
                            if (!Zen.gesture(Zen.gestDouble, state, context, onLaunch)) {
                                state.extras.lockNow()
                            }
                        }
                    },
                    onLongPress = {
                        if (!Zen.longPress(state, context, onLaunch)) {
                            if (!state.sw.on("up")) {
                                state.settingsPage = "switches"
                                state.settingsOpen = true
                            }
                        }
                    }
                )
            }
            // Do ungli se upar / neeche swipe (Settings > Gestures > Blind gestures).
            .twoFingerSwipe { up ->
                Zen.gesture(if (up) Zen.gestTwoUp else Zen.gestTwoDown, state, context, onLaunch)
            }
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(start = 32.dp, end = if (railVisible) 52.dp else 32.dp)
    ) {
        // Clock par tap = Clock app (alarms). Settings ab sirf drawer ke neeche "Mist settings" se.
        if (clockInColumn && state.sw.on("clock")) {
            Pressable(
                onClick = { Actions.openClock(context) },
                onLongClick = { state.startClockMove() },
                modifier = Modifier.padding(top = 40.dp)
            ) {
                ClockBlock(style = state.clockStyle)
            }
        } else {
            // Clock upar tair raha hai: apps ko poori jagah milti hai.
            Spacer(Modifier.height(24.dp))
        }

        // Folder tiles (Settings > Folder tiles): "Top" position mein clock ke neeche.
        if (state.tilesOn && state.tileTop) {
            Spacer(Modifier.height(12.dp))
            HomeTiles(state = state, onLaunch = onLaunch)
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(bottom = if (state.tilesOn && !state.tileTop) 16.dp else 40.dp),
            contentAlignment = when {
                leftAlign -> Alignment.CenterStart
                iconMode -> Alignment.Center
                else -> Alignment.BottomStart
            }
        ) {
            Column(
                modifier = (if (iconMode && !leftAlign) Modifier.widthIn(max = 250.dp).fillMaxWidth() else Modifier)
                    .verticalScroll(scroll, enabled = scroll.maxValue > 0),
                horizontalAlignment = if (stacked && !leftAlign) Alignment.CenterHorizontally else Alignment.Start
            ) {
                if (Zen.active) {
                    ZenBanner(state)
                } else if (state.focusMode) {
                    SectionLabel("FOCUS MODE ON")
                }
                if (showMusic) {
                    SectionLabel("HEADPHONES CONNECTED")
                    state.musicApps.forEach { app ->
                        HomeEntry(
                            app = app,
                            homeStyle = homeStyle,
                            nameSize = nameSize,
                            iconNameSize = iconNameSize,
                            onClick = { onLaunch(app) },
                            onLongClick = { state.sheetApp = app }
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                }

                if (!state.sw.on("apps")) {
                    // Home apps band.
                } else if (pinned.isEmpty()) {
                    MistText(
                        text = "Swipe up for all apps\n" +
                            "Swipe down to search\n" +
                            "Swipe right for folders\n" +
                            "Long-press an app to pin it here\n" +
                            "Tap the clock for alarms, hold it to move\n" +
                            "Hold a pinned app, then choose Move on home\n" +
                            "Mist settings: bottom of the app drawer",
                        style = TextStyle(
                            color = theme.dim,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Light,
                            lineHeight = 28.sp,
                            shadow = theme.shadow
                        )
                    )
                } else {
                    flowing.forEach { app ->
                        Box(Modifier.onGloballyPositioned { measured[app.key] = it.positionInRoot() }) {
                            HomeEntry(
                                app = app,
                                homeStyle = homeStyle,
                                nameSize = nameSize,
                                iconNameSize = iconNameSize,
                                onClick = { onLaunch(app) },
                                onLongClick = { state.sheetApp = app }
                            )
                        }
                        // Focus mode mein notifications home se hat jaate hain.
                        val list = if (state.focusMode || !state.sw.on("notif")) emptyList<NotifItem>() else notifs[app.packageName].orEmpty()
                        val latest = list.firstOrNull()
                        if (latest != null) {
                            NotifBlock(
                                item = latest,
                                extra = list.size - 1,
                                indent = notifIndent,
                                expanded = expandedKey == latest.key,
                                onToggle = { onExpand(if (expandedKey == latest.key) null else latest.key) },
                                onDone = { onExpand(null) }
                            )
                        }
                    }
                }
            }
        }

        // Folder tiles: "Bottom" position mein home ke bilkul neeche.
        if (state.tilesOn && !state.tileTop) {
            HomeTiles(state = state, onLaunch = onLaunch)
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    val theme = LocalTheme.current
    MistText(
        text = text,
        modifier = Modifier.padding(bottom = 6.dp),
        style = TextStyle(
            color = theme.faint,
            fontSize = 12.sp,
            letterSpacing = 2.sp,
            fontWeight = FontWeight.Medium,
            shadow = theme.shadow
        )
    )
}

/** Home ki ek app row: sirf naam / icon + naam (side) / icon ke neeche naam. */
@Composable
private fun HomeEntry(
    app: AppEntry,
    homeStyle: Int,
    nameSize: Int,
    iconNameSize: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val theme = LocalTheme.current
    val look = LocalIconStyle.current.look

    when (homeStyle) {
        LauncherState.HOME_ICON_SIDE -> {
            Pressable(onClick = onClick, onLongClick = onLongClick) { pressed ->
                Row(
                    modifier = Modifier
                        .padding(vertical = 11.dp)
                        .alpha(if (pressed) 0.5f else 1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (look != LOOK_TEXT) {
                        AppIcon(app, 46.dp)
                        Spacer(Modifier.width(18.dp))
                    }
                    MistText(
                        text = app.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            color = theme.text,
                            fontSize = (iconNameSize * Zen.labelScale()).sp,
                            fontWeight = FontWeight.Light,
                            shadow = theme.shadow
                        )
                    )
                }
            }
        }

        LauncherState.HOME_ICON_ABOVE -> {
            Pressable(onClick = onClick, onLongClick = onLongClick) { pressed ->
                Column(
                    modifier = Modifier
                        .padding(vertical = 10.dp)
                        .alpha(if (pressed) 0.5f else 1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (look != LOOK_TEXT) {
                        AppIcon(app, 52.dp)
                        Spacer(Modifier.height(8.dp))
                    }
                    if (Zen.labelMode != 2 || look == LOOK_TEXT) {
                        MistText(
                            text = app.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                color = theme.text,
                                fontSize = ((iconNameSize - 4).coerceAtLeast(13) * Zen.labelScale()).sp,
                                fontWeight = FontWeight.Normal,
                                shadow = theme.shadow
                            )
                        )
                    }
                }
            }
        }

        else -> HomeAppItem(app = app, size = nameSize, onClick = onClick, onLongClick = onLongClick)
    }
}

@Composable
private fun HomeAppItem(app: AppEntry, size: Int, onClick: () -> Unit, onLongClick: () -> Unit) {
    val theme = LocalTheme.current
    Pressable(onClick = onClick, onLongClick = onLongClick) { pressed ->
        MistText(
            text = app.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                color = theme.text,
                fontSize = size.sp,
                fontWeight = FontWeight.Light,
                shadow = theme.shadow
            ),
            modifier = Modifier
                .padding(vertical = 8.dp)
                .alpha(if (pressed) 0.5f else 1f)
        )
    }
}

/** App ke neeche latest notification; tap karke khol ke reply kar sakte ho. */
@Composable
private fun NotifBlock(
    item: NotifItem,
    extra: Int,
    indent: Dp,
    expanded: Boolean,
    onToggle: () -> Unit,
    onDone: () -> Unit
) {
    val theme = LocalTheme.current
    val context = LocalContext.current
    var reply by remember(item.key) { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val canReply = item.replyAction != null

    LaunchedEffect(expanded) {
        if (expanded && canReply) {
            delay(150)
            runCatching { focus.requestFocus() }
        }
    }

    val send: () -> Unit = {
        val message = reply.trim()
        if (message.isNotEmpty()) {
            if (NotifActions.reply(context, item, message)) {
                reply = ""
                onDone()
            } else {
                Toast.makeText(context, "Couldn't send reply", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(Modifier.padding(start = indent, bottom = 8.dp)) {
        Pressable(onClick = onToggle) { pressed ->
            Column(Modifier.alpha(if (pressed) 0.5f else 1f)) {
                if (expanded) {
                    if (item.title.isNotBlank()) {
                        MistText(
                            text = item.title,
                            style = TextStyle(
                                color = theme.text,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Medium,
                                shadow = theme.shadow
                            )
                        )
                    }
                    if (item.text.isNotBlank()) {
                        MistText(
                            text = item.text,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                color = theme.dim,
                                fontSize = 15.sp,
                                shadow = theme.shadow
                            )
                        )
                    }
                } else {
                    val line = listOf(item.title, item.text)
                        .filter { it.isNotBlank() }
                        .joinToString(": ")
                    MistText(
                        text = if (extra > 0) "$line  +$extra" else line,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            color = theme.dim,
                            fontSize = 15.sp,
                            shadow = theme.shadow
                        )
                    )
                }
            }
        }

        if (expanded) {
            if (canReply) {
                BasicTextField(
                    value = reply,
                    onValueChange = { reply = it },
                    singleLine = true,
                    textStyle = TextStyle(color = theme.text, fontSize = 16.sp).withFont(),
                    cursorBrush = SolidColor(theme.text),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { send() }),
                    modifier = Modifier
                        .padding(top = 10.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(theme.field)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .focusRequester(focus),
                    decorationBox = { inner ->
                        Box {
                            if (reply.isEmpty()) {
                                MistText(
                                    text = "Reply",
                                    style = TextStyle(color = theme.faint, fontSize = 16.sp)
                                )
                            }
                            inner()
                        }
                    }
                )
            }
            Row(Modifier.padding(top = 2.dp)) {
                if (canReply) {
                    NotifButton("Send") { send() }
                }
                NotifButton("Open") {
                    // App sahi se khule: sender ko background-start allow karna padta hai (Android 14/15).
                    if (!NotifActions.open(context, item)) {
                        Toast.makeText(context, "Couldn't open app", Toast.LENGTH_SHORT).show()
                    }
                    onDone()
                }
                NotifButton("Clear") {
                    NotifActions.dismiss(item)
                    onDone()
                }
            }
        }
    }
}

@Composable
private fun NotifButton(label: String, onClick: () -> Unit) {
    val theme = LocalTheme.current
    Pressable(onClick = onClick) { pressed ->
        MistText(
            text = label,
            modifier = Modifier
                .padding(end = 22.dp, top = 8.dp, bottom = 4.dp)
                .alpha(if (pressed) 0.5f else 1f),
            style = TextStyle(
                color = theme.accent,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                shadow = theme.shadow
            )
        )
    }
}

/** Clock: Minimal, Stacked, Classic, aur 3 modern widgets: Typography, Geometric ring, Split card (ClockStyles.kt). */
@Composable
private fun ClockBlock(style: Int) {
    val theme = LocalTheme.current
    val context = LocalContext.current
    val font = LocalMistFont.current.font
    val is24 = remember { android.text.format.DateFormat.is24HourFormat(context) }
    val timeFormat = remember(is24) {
        SimpleDateFormat(if (is24) "HH:mm" else "h:mm", Locale.getDefault())
    }
    val hourFormat = remember(is24) {
        SimpleDateFormat(if (is24) "HH" else "h", Locale.getDefault())
    }
    val minuteFormat = remember { SimpleDateFormat("mm", Locale.getDefault()) }
    val dateFormat = remember(font) { SimpleDateFormat(font.datePattern, Locale.getDefault()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Minute badalte hi update (har 10 sec jagne ki jagah): battery bhi bachti hai.
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(60_000L - now % 60_000L + 30L)
        }
    }

    val date = Date(now)
    val dateText = dateFormat.format(date).let { if (font.dateUpper) it.uppercase(Locale.getDefault()) else it }

    when (style) {
        LauncherState.CLOCK_TYPO -> TypographyClock(now = now, is24 = is24)

        LauncherState.CLOCK_RING -> RingClock(now = now, is24 = is24)

        LauncherState.CLOCK_CARD -> CardClock(now = now, is24 = is24)

        LauncherState.CLOCK_MINIMAL -> {
            Row(verticalAlignment = Alignment.Bottom) {
                MistText(
                    text = timeFormat.format(date),
                    style = TextStyle(
                        color = theme.text,
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Light,
                        shadow = theme.shadow
                    )
                )
                Spacer(Modifier.width(14.dp))
                MistText(
                    text = dateText,
                    modifier = Modifier.padding(bottom = 7.dp),
                    style = TextStyle(
                        color = theme.dim,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Normal,
                        shadow = theme.shadow
                    )
                )
            }
        }

        LauncherState.CLOCK_STACKED -> {
            Column {
                val bigStyle = TextStyle(
                    color = theme.text,
                    fontSize = 76.sp,
                    lineHeight = 70.sp,
                    fontWeight = FontWeight.Light,
                    shadow = theme.shadow
                )
                MistText(text = hourFormat.format(date), style = bigStyle)
                MistText(text = minuteFormat.format(date), style = bigStyle)
                MistText(
                    text = dateText,
                    modifier = Modifier.padding(top = 8.dp),
                    style = TextStyle(
                        color = theme.dim,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Normal,
                        shadow = theme.shadow
                    )
                )
            }
        }

        else -> {
            Column {
                MistText(
                    text = timeFormat.format(date),
                    style = TextStyle(
                        color = theme.text,
                        fontSize = 64.sp,
                        fontWeight = FontWeight.ExtraLight,
                        shadow = theme.shadow
                    )
                )
                MistText(
                    text = dateText,
                    style = TextStyle(
                        color = theme.dim,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Normal,
                        shadow = theme.shadow
                    )
                )
            }
        }
    }
}
