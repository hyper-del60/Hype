package com.mist.launcher

import android.app.usage.UsageStatsManager
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.produceState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import android.content.Context
import android.content.pm.ApplicationInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import android.text.format.DateFormat
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Date
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val DRAWER_SPATIAL = 3
const val DRAWER_CANVAS = 4

private val Ink = Color(0xFF0F1117)
private val Soft = Color(0x99FFFFFF)

@Composable
fun SpatialDrawerHost(state: LauncherState, onLaunch: (AppEntry) -> Unit) {
    // Picture jaisa dark glass look, chahe launcher theme koi bhi ho.
    CompositionLocalProvider(LocalTheme provides Themes[0]) {
        SpatialIcons(state) {
            if (state.drawerStyle == DRAWER_CANVAS) CanvasDrawer(state, onLaunch)
            else SpatialListDrawer(state, onLaunch)
        }
    }
}

private fun Modifier.glass(shape: Shape, pressed: Boolean = false): Modifier = this
    .clip(shape)
    .background(Color.White.copy(alpha = if (pressed) 0.15f else 0.06f))
    .border(1.dp, Color.White.copy(alpha = 0.13f), shape)

@Composable
private fun Backdrop(shift: () -> Offset = { Offset.Zero }) {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Ink)
        drawRect(Brush.radialGradient(listOf(Color(0xFF25214A), Color.Transparent),
            center = Offset(size.width * 0.2f, size.height * 0.15f), radius = size.width))
        drawRect(Brush.radialGradient(listOf(Color(0xFF123040), Color.Transparent),
            center = Offset(size.width * 0.85f, size.height * 0.75f), radius = size.width))
        val step = 36.dp.toPx()
        val s = shift()
        var x = s.x.mod(step)
        while (x < size.width) {
            var y = s.y.mod(step)
            while (y < size.height) {
                drawCircle(Color.White.copy(alpha = 0.08f), 1.5.dp.toPx(), Offset(x, y))
                y += step
            }
            x += step
        }
    }
}

@Composable
private fun Label(text: String, size: Float = 15f, color: Color = Color.White, modifier: Modifier = Modifier) {
    MistText(
        text = text,
        modifier = modifier,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = TextStyle(color = color, fontSize = (size * LocalTextScale.current).sp, fontWeight = FontWeight.Medium)
    )
}

@Composable
private fun Chip(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Pressable(onClick = onClick, modifier = modifier) { pressed ->
        Label(text, 13f, modifier = Modifier
            .clip(CircleShape)
            .background(Color(0xE612141C))
            .glass(CircleShape, pressed)
            .padding(horizontal = 16.dp, vertical = 11.dp))
    }
}

private fun hasDot(state: LauncherState, app: AppEntry) =
    state.showDots && NotificationStore.byPackage.containsKey(app.packageName)

private fun categoryName(category: Int): String = when (category) {
    ApplicationInfo.CATEGORY_GAME -> "Game"
    ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO, ApplicationInfo.CATEGORY_IMAGE -> "Media"
    ApplicationInfo.CATEGORY_SOCIAL -> "Social"
    ApplicationInfo.CATEGORY_NEWS -> "News"
    ApplicationInfo.CATEGORY_MAPS -> "Maps"
    ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Work"
    else -> "App"
}

// ------------------------------------------------------------ Spatial UI

private const val PAGE_DRAWER = 0
private const val PAGE_HOME = 1
private const val PAGE_APPS = 2

@Composable
private fun SpatialIcons(state: LauncherState, content: @Composable () -> Unit) {
    val style = if (state.spatialIcons) LocalIconStyle.current else IconStyle(LOOK_TEXT, state.styledIcons)
    CompositionLocalProvider(LocalIconStyle provides style, content = content)
}

/** Phone jhukane par -1..1 ka halka offset. Sirf tab chalta hai jab home saamne ho (battery). */
@Composable
private fun rememberTilt(on: Boolean): State<Offset> {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val tilt = remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(on, owner) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var base: Offset? = null
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val now = Offset(event.values[0], event.values[1]) / 9.8f
                // Jis angle par phone pakda hai wahi dheere dheere naya center ban jaata hai.
                val center = base?.let { it + (now - it) * 0.01f } ?: now
                base = center
                val d = now - center
                val target = Offset((d.x * 3f).coerceIn(-1f, 1f), (d.y * 3f).coerceIn(-1f, 1f))
                tilt.value = tilt.value + (target - tilt.value) * 0.15f
            }
            override fun onAccuracyChanged(s: Sensor?, accuracy: Int) {}
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && sensor != null) {
                base = null
                manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
            }
            if (event == Lifecycle.Event.ON_PAUSE) manager.unregisterListener(listener)
        }
        if (on) owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            manager.unregisterListener(listener)
            tilt.value = Offset.Zero
        }
    }
    return tilt
}

private fun Modifier.tilt(tilt: State<Offset>, depth: Float, on: Boolean): Modifier = graphicsLayer {
    val max = 4f + 8f * depth
    rotationY = tilt.value.x * max
    rotationX = tilt.value.y * max
    cameraDistance = 14f * density
    if (on) {
        scaleX = 1.06f
        scaleY = 1.06f
    }
}

/** Home Only mode: drawer nahi, har page par 20 apps. */
@Composable
private fun AppGrid(state: LauncherState, apps: List<AppEntry>, onLaunch: (AppEntry) -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f))
            .statusBarsPadding().navigationBarsPadding().padding(12.dp, 16.dp, 12.dp, 28.dp)
    ) {
        for (r in 0 until 5) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
                for (c in 0 until 4) {
                    val app = apps.getOrNull(r * 4 + c)
                    if (app == null) Spacer(Modifier.weight(1f))
                    else Pressable(
                        onClick = { onLaunch(app) },
                        onLongClick = { state.sheetApp = app },
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (LocalIconStyle.current.look != LOOK_TEXT) AppIcon(app, 48.dp)
                            Spacer(Modifier.height(6.dp))
                            Label(if (hasDot(state, app)) "• ${app.label}" else app.label, 12f)
                        }
                    }
                }
            }
        }
        Chip("Mist settings", Modifier.align(Alignment.CenterHorizontally)) { state.openSettings() }
    }
}

/** Home button, swipe aur A-Z rail se pager ko sahi page par le jaana. */
@Composable
private fun PagerJumps(state: LauncherState, pager: PagerState, pages: List<List<AppEntry>>, home: Int, first: Int) {
    val start = remember { state.appsTick }
    LaunchedEffect(state.homeTick) { pager.animateScrollToPage(home) }
    LaunchedEffect(state.appsTick) { if (state.appsTick != start) pager.animateScrollToPage(first) }
    LaunchedEffect(state.scrubLetter) {
        val letter = state.scrubLetter ?: return@LaunchedEffect
        val index = pages.indexOfFirst { page -> page.any { bucketOf(it.label) == letter } }
        if (index >= 0) pager.scrollToPage(first + index)
    }
}

/** Classic home + Only Home screen: page 0 wahi purana home, aage saare apps. */
@Composable
fun HomeOnly(state: LauncherState, onLaunch: (AppEntry) -> Unit) {
    val pages = state.drawerApps.chunked(20)
    val moving = state.clockMoveMode || state.homeMoveMode || state.widgets.moveMode
    val pager = rememberPagerState { pages.size + 1 }
    PagerJumps(state, pager, pages, home = 0, first = 1)
    LaunchedEffect(moving) { if (moving) pager.scrollToPage(0) }
    HorizontalPager(
        state = pager,
        userScrollEnabled = !moving,
        // Rail chalte waqt home zinda rahe, warna ungli ka gesture toot jaata hai.
        beyondViewportPageCount = if (state.scrubLetter != null) pages.size else 0,
        modifier = Modifier.fillMaxSize()
    ) { page ->
        if (page == 0) HomeScreen(state, onLaunch)
        else CompositionLocalProvider(LocalTheme provides Themes[0]) {
            AppGrid(state, pages.getOrNull(page - 1).orEmpty(), onLaunch)
        }
    }
}

private fun doubleTapLock(state: LauncherState, context: Context, onLaunch: (AppEntry) -> Unit) {
    if ((state.spatialButtons and 16) != 0 && !Zen.gesture(Zen.gestDouble, state, context, onLaunch)) {
        state.extras.lockNow()
    }
}

/** Home screen: Hybrid (Widgets | Home | Apps) ya Free 2D Canvas. */
@Composable
fun SpatialHome(state: LauncherState, onLaunch: (AppEntry) -> Unit) {
    val normal = LocalTheme.current
    val gyro = state.spatialGyro && !state.widgets.moveMode
    val tilt = rememberTilt(gyro && !state.drawerOpen && !state.searchOpen && !state.settingsOpen)
    if (state.spatialHome == 2) {
        CompositionLocalProvider(LocalTheme provides Themes[0]) {
            Box(Modifier.fillMaxSize().background(Ink)) {
                Box(Modifier.fillMaxSize().tilt(tilt, state.spatialDepth, gyro)) {
                    SpatialIcons(state) { CanvasDrawer(state, onLaunch, home = true) }
                }
            }
        }
        return
    }
    val pages = if (state.homeOnly) state.drawerApps.chunked(20) else emptyList()
    val count = if (state.homeOnly) 2 + pages.size else 3
    val pager = rememberPagerState(initialPage = 1) { count }
    val moving = state.widgets.moveMode
    PagerJumps(state, pager, pages, home = 1, first = 2)
    LaunchedEffect(moving) { if (moving) pager.scrollToPage(0) }
    Box(Modifier.fillMaxSize()) {
        Backdrop()
        HorizontalPager(state = pager, userScrollEnabled = !moving, modifier = Modifier.fillMaxSize().tilt(tilt, state.spatialDepth, gyro)) { page ->
            Box(Modifier.fillMaxSize().graphicsLayer {
                val off = abs(pager.currentPage - page + pager.currentPageOffsetFraction).coerceAtMost(1f)
                scaleX = 1f - 0.3f * state.spatialDepth * off
                scaleY = scaleX
                alpha = 1f - 0.5f * off
            }) {
                if (page == 0) {
                    if (moving) {
                        HomeWidgets(state)
                        Chip("Done", Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(32.dp)) { state.endWidgetMove() }
                    } else CompositionLocalProvider(LocalTheme provides Themes[0]) {
                        SpatialIcons(state) { ZoneWidgets(state, onLaunch) }
                    }
                } else if (page >= 2 && state.homeOnly) {
                    CompositionLocalProvider(LocalTheme provides Themes[0]) {
                        SpatialIcons(state) { AppGrid(state, pages.getOrNull(page - 2).orEmpty(), onLaunch) }
                    }
                } else if (page == 2) {
                    CompositionLocalProvider(LocalTheme provides Themes[0]) {
                        DrawerScales(state) { SpatialIcons(state) { SpatialListDrawer(state, onLaunch, PAGE_APPS) } }
                    }
                } else {
                    CompositionLocalProvider(LocalTheme provides Themes[0]) {
                        SpatialIcons(state) { SpatialListDrawer(state, onLaunch, PAGE_HOME) }
                    }
                }
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(count) {
                val on = pager.currentPage == it
                Box(Modifier.size(if (on) 22.dp else 7.dp, 7.dp).clip(CircleShape).background(Color.White.copy(alpha = if (on) 0.95f else 0.35f)))
            }
        }
    }
}

@Composable
private fun SpatialHeader() {
    val context = LocalContext.current
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            delay(5000)
        }
    }
    val hour = if (DateFormat.is24HourFormat(context)) "HH" else "hh"
    Column(Modifier.padding(start = 4.dp, top = 24.dp, bottom = 8.dp)) {
        Label(DateFormat.format("EEE · MMM d", now).toString().uppercase(), 13f, Soft)
        Label(DateFormat.format(hour, now).toString(), 72f)
        Label(DateFormat.format("mm", now).toString(), 72f, Color(0xCCFFFFFF))
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Mist Dark", "2.5D Depth").forEach {
                Label(it, 12f, modifier = Modifier.glass(CircleShape).padding(14.dp, 8.dp))
            }
        }
    }
}

private sealed interface SRow {
    object Header : SRow
    object Search : SRow
    data class Title(val text: String) : SRow
    data class Letter(val letter: Char) : SRow
    data class Tiles(val apps: List<AppEntry>) : SRow
    data class Dir(val folder: Folder) : SRow
    data class Item(val app: AppEntry) : SRow
    object Settings : SRow
}

@Composable
private fun SpatialListDrawer(state: LauncherState, onLaunch: (AppEntry) -> Unit, page: Int = PAGE_DRAWER) {
    val context = LocalContext.current
    val apps = state.drawerApps
    val letters = state.drawerLetters
    val pinned = state.pinnedApps.filter { it.key !in state.hiddenKeys }
    val folders = state.folders
    val hidden = state.hiddenView && page != PAGE_HOME

    val categories = remember(apps) {
        apps.associate { app ->
            app.packageName to runCatching {
                categoryName(context.packageManager.getApplicationInfo(app.packageName, 0).category)
            }.getOrDefault("App")
        }
    }
    var openId by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    val rows = remember(query, openId, apps, pinned, folders, hidden, page, state.spatialButtons, Zen.holdTaken) {
        buildList<SRow> {
            if (page != PAGE_DRAWER) add(SRow.Header)
            add(SRow.Search)
            if (page != PAGE_APPS && !hidden && pinned.isNotEmpty()) {
                add(SRow.Title("PINNED TILES"))
                pinned.chunked(2).forEach { add(SRow.Tiles(it)) }
            }
            if (page != PAGE_APPS && !hidden && folders.isNotEmpty()) {
                add(SRow.Title("QUICK FOLDERS"))
                folders.forEach { f ->
                    add(SRow.Dir(f))
                    if (f.id == openId) state.folderApps(f).forEach { add(SRow.Item(it)) }
                }
            }
            if (hidden) add(SRow.Title("HIDDEN APPS"))
            var last: Char? = null
            if (page != PAGE_HOME) apps.filter { it.label.contains(query, ignoreCase = true) }.forEach { app ->
                val bucket = bucketOf(app.label)
                if (bucket != last) {
                    last = bucket
                    add(SRow.Letter(bucket))
                }
                add(SRow.Item(app))
            }
            if (page != PAGE_HOME || (state.spatialButtons and 4) != 0 || Zen.holdTaken) add(SRow.Settings)
        }
    }

    val listState = rememberLazyListState()
    val scrub = state.scrubLetter
    LaunchedEffect(scrub, rows) {
        if (scrub == null) return@LaunchedEffect
        val index = if (scrub == RAIL_STAR) 0 else rows.indexOfFirst { it is SRow.Letter && it.letter == scrub }
        if (index >= 0) listState.scrollToItem(index)
    }

    // Top par neeche kheencho to drawer band.
    val closeAt = with(LocalDensity.current) { 110.dp.toPx() }
    val pullToClose = remember(closeAt, page) {
        object : NestedScrollConnection {
            private var pulled = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (consumed.y != 0f) pulled = 0f
                pulled += available.y
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                val swipes = (state.spatialButtons and 8) != 0
                if (page != PAGE_HOME) {
                    if (pulled > closeAt) state.closeAll()
                } else if (swipes && pulled > closeAt && state.sw.on("down")) {
                    if (state.swipeDownSearch) state.openSearch() else Actions.expandNotifications(context)
                } else if (swipes && pulled < -closeAt && state.sw.on("up")) {
                    state.openDrawer()
                }
                pulled = 0f
                return Velocity.Zero
            }
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                pulled = 0f
                return Velocity.Zero
            }
        }
    }

    val railOn = page != PAGE_HOME && state.railDrawer && letters.size > 1
    val card = RoundedCornerShape(22.dp)

    Box(Modifier.fillMaxSize().pointerInput(page) {
        detectTapGestures(
            onDoubleTap = { if (page == PAGE_HOME) doubleTapLock(state, context, onLaunch) },
            onLongPress = { if (page == PAGE_HOME && !Zen.longPress(state, context, onLaunch)) state.openSettings() }
        )
    }) {
        Backdrop()
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().statusBarsPadding().nestedScroll(pullToClose),
            contentPadding = PaddingValues(start = 18.dp, end = if (railOn) 56.dp else 18.dp, top = 20.dp, bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(rows) { row ->
                when (row) {
                    SRow.Header -> if (page == PAGE_APPS) ZoneHead("03", "App Drawer", "${apps.size} apps") else SpatialHeader()
                    SRow.Search -> if (page == PAGE_APPS) Field(query, "Filter A–Z drawer...", { query = it }) else Pressable(onClick = { state.openSearch() }, modifier = Modifier.fillMaxWidth()) { p ->
                        Row(Modifier.fillMaxWidth().glass(CircleShape, p).padding(18.dp, 15.dp), verticalAlignment = Alignment.CenterVertically) {
                            GlyphIcon(Glyph.SEARCH, Soft, Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Label("Search apps or folders...", 15f, Soft)
                        }
                    }
                    is SRow.Title -> Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 12.dp)) {
                        Label(row.text, 12f, Soft, Modifier.weight(1f))
                        if (row.text == "PINNED TILES") Label("Scroll ↓", 12f, Soft)
                    }
                    is SRow.Letter -> Label(row.letter.toString(), 14f, Color(0xFFA9B4FF), Modifier.padding(start = 4.dp, top = 8.dp))
                    is SRow.Tiles -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.apps.forEach { app ->
                            Pressable(
                                onClick = { onLaunch(app) },
                                onLongClick = { state.sheetApp = app },
                                modifier = Modifier.weight(1f)
                            ) { p ->
                                Row(Modifier.fillMaxWidth().glass(card, p).padding(12.dp, 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (LocalIconStyle.current.look != LOOK_TEXT) {
                                        Box(Modifier.size(42.dp).glass(RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                                            AppIcon(app, 28.dp)
                                        }
                                        Spacer(Modifier.width(10.dp))
                                    }
                                    Column {
                                        Label(app.label)
                                        Label(if (hasDot(state, app)) "New notification" else categories[app.packageName] ?: "App", 12f, Soft)
                                    }
                                }
                            }
                        }
                        if (row.apps.size == 1) Spacer(Modifier.weight(1f))
                    }
                    is SRow.Dir -> Pressable(
                        onClick = { openId = if (openId == row.folder.id) null else row.folder.id },
                        onLongClick = { state.openFolders() },
                        modifier = Modifier.fillMaxWidth()) { p ->
                        Row(Modifier.fillMaxWidth().glass(card, p).padding(18.dp, 14.dp)) {
                            state.folderApps(row.folder).firstOrNull()?.let { AppIcon(it, 22.dp); Spacer(Modifier.width(14.dp)) }
                            Label(row.folder.name, modifier = Modifier.weight(1f))
                            Label("${row.folder.keys.size} apps", 12f, Soft)
                        }
                    }
                    is SRow.Item -> Pressable(
                        onClick = { onLaunch(row.app) },
                        onLongClick = { state.sheetApp = row.app },
                        modifier = Modifier.fillMaxWidth()
                    ) { p ->
                        Row(Modifier.fillMaxWidth().glass(card, p).padding(18.dp, 13.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (LocalIconStyle.current.look != LOOK_TEXT) {
                                AppIcon(row.app, 26.dp)
                                Spacer(Modifier.width(14.dp))
                            }
                            Label(row.app.label, modifier = Modifier.weight(1f))
                            if (hasDot(state, row.app)) Box(Modifier.padding(end = 8.dp).size(7.dp).clip(CircleShape).background(Color.White))
                            Label(if (row.app.key in state.pinnedKeys) "★" else categories[row.app.packageName] ?: "App", 12f, Soft)
                        }
                    }
                    SRow.Settings -> Chip("Mist settings", Modifier.padding(top = 12.dp)) { state.openSettings() }
                }
            }
        }
        if (railOn) {
            AlphabetScroller(
                letters = letters,
                touchY = state.railTouchY,
                onTouchY = { state.railTouchY = it },
                onLetter = { ch -> state.scrubLetter = ch },
                onRelease = { state.scrubLetter = null },
                modifier = Modifier.align(Alignment.BottomEnd).statusBarsPadding().fillMaxHeight()
                    .padding(bottom = 124.dp).width(52.dp)
            )
        }
    }
}

// ------------------------------------------------------------ Zone 1 + shared

@Composable
private fun ZoneHead(n: String, title: String, chip: String, onChip: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Label("SPATIAL ZONE $n", 12f, Soft)
            Label(title, 24f)
        }
        Chip(chip, onClick = onChip)
    }
}

@Composable
private fun Field(value: String, hint: String, onChange: (String) -> Unit, onDone: () -> Unit = {}) {
    BasicTextField(
        value, onChange, singleLine = true,
        textStyle = TextStyle(color = Color.White, fontSize = 15.sp), cursorBrush = SolidColor(Color.White),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier.fillMaxWidth().glass(CircleShape).padding(18.dp, 14.dp),
        decorationBox = { inner -> Box { if (value.isEmpty()) Label(hint, 15f, Soft); inner() } }
    )
}

@Composable
private fun ZoneWidgets(state: LauncherState, onLaunch: (AppEntry) -> Unit) {
    val context = LocalContext.current
    val store = state.widgets
    val card = RoundedCornerShape(28.dp)
    val box = Modifier.fillMaxWidth().glass(card).padding(20.dp)
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var draft by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            if (store.focusRunning && store.focusEndAt <= now) store.focusResetTimer()
            delay(500)
        }
    }
    LaunchedEffect(store.weatherCity, store.weatherF) {
        if (store.weatherCity.isNotBlank()) WidgetData.fetchWeather(store.weatherCity, store.weatherF)?.let { store.saveWeather(it) }
    }
    val minutes by produceState<Long?>(null, state.usageAccess, state.apps) {
        value = if (!state.usageAccess) null else withContext(Dispatchers.IO) {
            val start = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
            }.timeInMillis
            val stats = (context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager)
                .queryAndAggregateUsageStats(start, System.currentTimeMillis())
            state.apps.map { it.packageName }.toSet().sumOf { stats[it]?.totalTimeInForeground ?: 0L } / 60_000L
        }
    }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 18.dp, bottom = 80.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ZoneHead("01", "Focus & Widgets", "Edit") { state.openSettings() }

        val total = store.focusMinutes * 60_000L
        val left = WidgetMath.focusRemaining(store.focusRunning, store.focusEndAt, store.focusLeft, now)
        Column(box, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row {
                Label(store.focusLabel + " Timer", 16f, modifier = Modifier.weight(1f))
                Label(if (store.focusRunning) "RUNNING" else "READY", 12f, Color(0xFFA9B4FF))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label(WidgetMath.mmss(left), 48f, modifier = Modifier.weight(1f))
                Chip(if (store.focusRunning) "Pause" else "Start") {
                    val t = System.currentTimeMillis()
                    if (store.focusRunning) store.focusPause(t) else store.focusStart(t)
                }
                Spacer(Modifier.width(8.dp))
                Chip("↺") { store.focusResetTimer() }
            }
            Box(Modifier.fillMaxWidth((left.toFloat() / total).coerceIn(0f, 1f)).height(4.dp).clip(CircleShape).background(Color(0xFF8FA8FF)))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            val small = Modifier.weight(1f).glass(card).padding(20.dp)
            val w = store.weather
            Column(small) {
                Label("WEATHER", 12f, Soft)
                Label(if (w == null) "--°" else "${w.temp.roundToInt()}°" + if (store.weatherF) "F" else "C", 36f)
                Label(if (w == null) "Edit se city daalein" else WidgetMath.weatherText(w.code) + " · " + w.city, 12f, Soft)
            }
            Column(small) {
                Label("SCREEN TIME", 12f, Soft)
                Label(minutes?.let { "%.1f hr".format(it / 60f) } ?: "--", 36f)
                Label(if (state.usageAccess) "Aaj" else "Usage access dein", 12f, Soft)
            }
        }

        Column(box, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Label("Quick Notes", 16f)
            store.checklist.forEachIndexed { i, item ->
                Pressable(onClick = { store.checkToggle(i) }, onLongClick = { store.checkRemove(i) }, modifier = Modifier.fillMaxWidth()) { p ->
                    Label((if (item.done) "✓ " else "• ") + item.text, 14f, modifier = Modifier.fillMaxWidth().glass(card, p).padding(16.dp, 12.dp))
                }
            }
            Field(draft, "+ Naya note", { draft = it }) { store.checkAdd(draft); draft = "" }
        }

        state.folders.forEach { folder ->
            val apps = state.folderApps(folder)
            Column(box, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row {
                    Label(folder.name + " Folder", 16f, modifier = Modifier.weight(1f))
                    Label("${apps.size} apps", 12f, Soft)
                }
                apps.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { app ->
                            Pressable(onClick = { onLaunch(app) }, onLongClick = { state.sheetApp = app }, modifier = Modifier.weight(1f)) { p ->
                                Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(18.dp), p).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    AppIcon(app, 22.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Label(app.label, 14f)
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        if (state.folders.isEmpty()) Chip("+ Folder banayein") { state.openFolders() }
    }
}

// ------------------------------------------------------------ Free 2D Canvas

/** Staggered grid (dp): beech mein clock card ki jagah khaali, paas wale cells pehle. */
private fun canvasCells(count: Int): List<Offset> {
    val span = ceil(sqrt(count.toDouble())).toInt() + 3
    val cells = ArrayList<Offset>()
    for (row in -span..span) for (col in -span..span) {
        val x = col * 172f + if (row % 2 != 0) 86f else 0f
        val y = row * 88f
        if (abs(x) >= 200f || abs(y) >= 130f) cells.add(Offset(x, y))
    }
    return cells.sortedBy { it.x * it.x + it.y * it.y * 2.2f }.take(count)
}

@Composable
private fun CanvasDrawer(state: LauncherState, onLaunch: (AppEntry) -> Unit, home: Boolean = false) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val apps = state.drawerApps
    val pinnedKeys = state.pinnedKeys

    // Pinned apps center ke sabse paas, phir A-Z bahar ki taraf.
    val placed = remember(apps, pinnedKeys, density) {
        val ordered = apps.sortedByDescending { it.key in pinnedKeys }
        ordered.zip(canvasCells(ordered.size)).map { (app, cell) ->
            val h = app.packageName.hashCode() and 0x7FFFFFFF
            val jitter = Offset((h % 15 - 7).toFloat(), (h / 15 % 21 - 10).toFloat())
            app to (cell + jitter) * density.density
        }
    }
    val maxX = placed.maxOfOrNull { abs(it.second.x) } ?: 0f
    val maxY = placed.maxOfOrNull { abs(it.second.y) } ?: 0f
    var openFolder by remember { mutableStateOf<String?>(null) }
    var showWidgets by remember { mutableStateOf(false) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var moving by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    fun flyTo(target: Offset) {
        moving?.cancel()
        moving = scope.launch { animate(Offset.VectorConverter, pan, target) { v, _ -> pan = v } }
    }

    // Home ke A-Z rail se letter chuno to canvas us app par pahunch jaata hai.
    val scrub = state.scrubLetter
    LaunchedEffect(scrub, placed) {
        if (scrub == null) return@LaunchedEffect
        val hit = placed.firstOrNull { bucketOf(it.first.label) == scrub }
        flyTo(if (scrub == RAIL_STAR || hit == null) Offset.Zero else -hit.second)
    }

    val format = remember { DateFormat.getTimeFormat(context) }
    var time by remember { mutableStateOf(format.format(Date())) }
    LaunchedEffect(Unit) {
        while (true) {
            time = format.format(Date())
            delay(5000)
        }
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().pointerInput(home) {
            detectTapGestures(
                onDoubleTap = { if (home) doubleTapLock(state, context, onLaunch) },
                onLongPress = { if (home && !Zen.longPress(state, context, onLaunch)) state.openSettings() }
            )
        }.pointerInput(maxX, maxY) {
            detectDragGestures(onDragStart = { moving?.cancel() }) { change, drag ->
                change.consume()
                val next = pan + drag
                pan = Offset(next.x.coerceIn(-maxX, maxX), next.y.coerceIn(-maxY, maxY))
            }
        }
    ) {
        val halfW = constraints.maxWidth / 2f
        val halfH = constraints.maxHeight / 2f
        val margin = with(density) { 100.dp.toPx() }
        // Sirf screen ke paas wale tiles banao.
        val visible by remember(placed, halfW, halfH) {
            derivedStateOf {
                placed.filter { abs(it.second.x + pan.x) < halfW + margin && abs(it.second.y + pan.y) < halfH + margin }
            }
        }

        Backdrop { pan }

        Column(
            Modifier.align(Alignment.Center)
                .offset { IntOffset(pan.x.roundToInt(), pan.y.roundToInt()) }
                .width(230.dp)
                .glass(RoundedCornerShape(36.dp))
                .pointerInput(home) {
                    if (home) detectTapGestures(onTap = { state.openDrawer() }, onLongPress = {
                        if (!Zen.longPress(state, context, onLaunch)) state.openSettings()
                    })
                }
                .padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Label(if (state.hiddenView) "HIDDEN APPS" else "SPATIAL CORE", 12f, Color(0xFFA9B4FF))
            Label(time, 40f)
            Label(if (!home) "" else (if (state.homeOnly) "" else "Tap: apps · ") + "Hold: " + (if (Zen.siteActive) "website" else if (Zen.holdTaken) "shortcut" else "settings"), 13f, Soft)
        }

        visible.forEach { (app, pos) ->
            key(app.key) {
                Pressable(
                    onClick = { onLaunch(app) },
                    onLongClick = { state.sheetApp = app },
                    modifier = Modifier.align(Alignment.Center)
                        .offset { IntOffset((pos.x + pan.x).roundToInt(), (pos.y + pan.y).roundToInt()) }
                        .graphicsLayer {
                            // Depth: center ke paas bada aur saaf, door chhota aur halka.
                            val dx = (pos.x + pan.x) / halfW
                            val dy = (pos.y + pan.y) / halfH
                            val d = sqrt(dx * dx + dy * dy).coerceAtMost(1.2f) / 1.2f
                            scaleX = 1.08f - 0.6f * state.spatialDepth * d
                            scaleY = scaleX
                            alpha = 1f - 1.1f * state.spatialDepth * d
                        }
                ) { p ->
                    Row(
                        Modifier.widthIn(max = 156.dp).glass(RoundedCornerShape(20.dp), p).padding(16.dp, 13.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (LocalIconStyle.current.look != LOOK_TEXT) {
                            AppIcon(app, 24.dp)
                            Spacer(Modifier.width(10.dp))
                        }
                        Label(app.label, 14f, modifier = Modifier.weight(1f, fill = false))
                        if (hasDot(state, app)) Box(Modifier.padding(start = 6.dp).size(7.dp).clip(CircleShape).background(Color.White))
                    }
                }
            }
        }

        Row(
            Modifier.align(Alignment.TopStart).statusBarsPadding().padding(16.dp).fillMaxWidth(0.7f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (home) Chip("Widgets") { showWidgets = true }
            if (!state.hiddenView) state.folders.forEach { f -> Chip(f.name) { openFolder = f.id } }
        }
        // Home par ye buttons Settings > Spatial Home se ON hote hain (default OFF).
        if (!home || (!state.homeOnly && (state.spatialButtons and 1) != 0)) {
            Chip(if (home) "Apps" else "✕", Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(16.dp)) {
                if (home) state.openDrawer() else state.closeAll()
            }
        }
        Row(
            Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!home || (state.spatialButtons and 2) != 0) Chip("Search") { state.openSearch() }
            if (!home || (state.spatialButtons and 4) != 0 || Zen.holdTaken) Chip("Settings") { state.openSettings() }
        }
        Chip("⌖ Center", Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp)) { flyTo(Offset.Zero) }

        state.folders.firstOrNull { it.id == openFolder }?.let { folder ->
            Column(
                Modifier.fillMaxSize().background(Ink)
                    .pointerInput(folder.id) { detectTapGestures { openFolder = null } }
                    .statusBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Label(folder.name, 22f)
                state.folderApps(folder).forEach { app -> Chip(app.label) { openFolder = null; onLaunch(app) } }
            }
        }
        if (home && (showWidgets || state.widgets.moveMode)) {
            Box(Modifier.fillMaxSize().background(Ink).pointerInput(Unit) { detectTapGestures { } }) {
                HomeWidgets(state)
                if (!state.widgets.master) Label("Settings mein widgets on karein", 14f, modifier = Modifier.align(Alignment.Center))
                Chip("Close", Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(32.dp)) {
                    if (state.widgets.moveMode) state.endWidgetMove()
                    showWidgets = false
                }
            }
        }
    }
}

// ------------------------------------------------------------ Canvas style search

@Composable
internal fun SearchBackdrop() = Backdrop()

/** Search ke apps floating glass tiles mein; X + Y drag, center wala sabse bada. */
@Composable
internal fun SearchCanvas(state: LauncherState, apps: List<AppEntry>, onLaunch: (AppEntry) -> Unit, modifier: Modifier) {
    val density = LocalDensity.current.density
    val placed = remember(apps, density) {
        val span = ceil(sqrt(apps.size.toDouble())).toInt() + 1
        val cells = (-span..span).flatMap { row ->
            (-span..span).map { col -> Offset(col * 164f + if (row % 2 != 0) 82f else 0f, row * 74f) }
        }.sortedBy { it.x * it.x + it.y * it.y * 2.2f }
        apps.zip(cells.map { it * density })
    }
    val maxX = placed.maxOfOrNull { abs(it.second.x) } ?: 0f
    val maxY = placed.maxOfOrNull { abs(it.second.y) } ?: 0f
    var pan by remember(placed) { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(
        modifier.clipToBounds().pointerInput(placed) {
            detectDragGestures { change, drag ->
                change.consume()
                val next = pan + drag
                pan = Offset(next.x.coerceIn(-maxX, maxX), next.y.coerceIn(-maxY, maxY))
            }
        }
    ) {
        val halfW = constraints.maxWidth / 2f
        val halfH = constraints.maxHeight / 2f
        val margin = 100f * density
        val visible by remember(placed, halfW, halfH) {
            derivedStateOf {
                placed.filter { abs(it.second.x + pan.x) < halfW + margin && abs(it.second.y + pan.y) < halfH + margin }
            }
        }
        visible.forEach { (app, pos) ->
            key(app.key) {
                Pressable(
                    onClick = { onLaunch(app) },
                    onLongClick = { state.sheetApp = app },
                    modifier = Modifier.align(Alignment.Center)
                        .offset { IntOffset((pos.x + pan.x).roundToInt(), (pos.y + pan.y).roundToInt()) }
                        .graphicsLayer {
                            val dx = (pos.x + pan.x) / halfW
                            val dy = (pos.y + pan.y) / halfH
                            val d = sqrt(dx * dx + dy * dy).coerceAtMost(1.2f) / 1.2f
                            scaleX = 1.06f - 0.5f * state.spatialDepth * d
                            scaleY = scaleX
                            alpha = 1f - 0.8f * state.spatialDepth * d
                        }
                ) { p ->
                    Row(
                        Modifier.widthIn(max = 156.dp).glass(RoundedCornerShape(20.dp), p).padding(16.dp, 13.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (LocalIconStyle.current.look != LOOK_TEXT) {
                            AppIcon(app, 24.dp)
                            Spacer(Modifier.width(10.dp))
                        }
                        Label(app.label, 14f, modifier = Modifier.weight(1f, fill = false))
                    }
                }
            }
        }
    }
}
