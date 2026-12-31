package com.mist.launcher

import android.content.pm.ApplicationInfo
import android.text.format.DateFormat
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
        if (state.drawerStyle == DRAWER_CANVAS) CanvasDrawer(state, onLaunch)
        else SpatialListDrawer(state, onLaunch)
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

private sealed interface SRow {
    object Search : SRow
    data class Title(val text: String) : SRow
    data class Letter(val letter: Char) : SRow
    data class Tiles(val apps: List<AppEntry>) : SRow
    data class Dir(val folder: Folder) : SRow
    data class Item(val app: AppEntry) : SRow
    object Settings : SRow
}

@Composable
private fun SpatialListDrawer(state: LauncherState, onLaunch: (AppEntry) -> Unit) {
    val context = LocalContext.current
    val apps = state.drawerApps
    val letters = state.drawerLetters
    val pinned = state.pinnedApps.filter { it.key !in state.hiddenKeys }
    val folders = state.folders
    val hidden = state.hiddenView

    val categories = remember(apps) {
        apps.associate { app ->
            app.packageName to runCatching {
                categoryName(context.packageManager.getApplicationInfo(app.packageName, 0).category)
            }.getOrDefault("App")
        }
    }
    val rows = remember(apps, pinned, folders, hidden) {
        buildList<SRow> {
            add(SRow.Search)
            if (!hidden && pinned.isNotEmpty()) {
                add(SRow.Title("PINNED TILES"))
                pinned.chunked(2).forEach { add(SRow.Tiles(it)) }
            }
            if (!hidden && folders.isNotEmpty()) {
                add(SRow.Title("QUICK FOLDERS"))
                folders.forEach { add(SRow.Dir(it)) }
            }
            if (hidden) add(SRow.Title("HIDDEN APPS"))
            var last: Char? = null
            apps.forEach { app ->
                val bucket = bucketOf(app.label)
                if (bucket != last) {
                    last = bucket
                    add(SRow.Letter(bucket))
                }
                add(SRow.Item(app))
            }
            add(SRow.Settings)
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
    val pullToClose = remember(closeAt) {
        object : NestedScrollConnection {
            private var pulled = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y > 0f) pulled += available.y else if (consumed.y != 0f) pulled = 0f
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pulled > closeAt) state.closeAll()
                pulled = 0f
                return Velocity.Zero
            }
        }
    }

    val railOn = state.railDrawer && letters.size > 1
    val card = RoundedCornerShape(22.dp)

    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
        Backdrop()
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().statusBarsPadding().nestedScroll(pullToClose),
            contentPadding = PaddingValues(start = 18.dp, end = if (railOn) 56.dp else 18.dp, top = 20.dp, bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(rows) { row ->
                when (row) {
                    SRow.Search -> Pressable(onClick = { state.openSearch() }, modifier = Modifier.fillMaxWidth()) { p ->
                        Row(Modifier.fillMaxWidth().glass(CircleShape, p).padding(18.dp, 15.dp), verticalAlignment = Alignment.CenterVertically) {
                            GlyphIcon(Glyph.SEARCH, Soft, Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Label("Search apps or folders...", 15f, Soft)
                        }
                    }
                    is SRow.Title -> Label(row.text, 12f, Soft, Modifier.padding(start = 4.dp, top = 12.dp))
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
                    is SRow.Dir -> Pressable(onClick = { state.openFolders() }, modifier = Modifier.fillMaxWidth()) { p ->
                        Row(Modifier.fillMaxWidth().glass(card, p).padding(18.dp, 14.dp)) {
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
                            Label(categories[row.app.packageName] ?: "App", 12f, Soft)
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
private fun CanvasDrawer(state: LauncherState, onLaunch: (AppEntry) -> Unit) {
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
        Modifier.fillMaxSize().pointerInput(maxX, maxY) {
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
                .padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Label(if (state.hiddenView) "HIDDEN APPS" else "SPATIAL CORE", 12f, Color(0xFFA9B4FF))
            Label(time, 40f)
            Label("Drag X & Y to explore", 13f, Soft)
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
                            scaleX = 1.08f - 0.3f * d
                            scaleY = scaleX
                            alpha = 1f - 0.55f * d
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

        Chip("Drag anywhere (X + Y)", Modifier.align(Alignment.TopStart).statusBarsPadding().padding(16.dp)) { }
        Chip("✕", Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(16.dp)) { state.closeAll() }
        Row(
            Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Chip("Search") { state.openSearch() }
            Chip("Settings") { state.openSettings() }
        }
        Chip("⌖ Center", Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp)) { flyTo(Offset.Zero) }
    }
}
