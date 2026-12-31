package com.mist.launcher

import androidx.compose.foundation.layout.height
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Niagara jaisi list ke andar ki cheezein: letter header, app, neeche ki tool row. */
private sealed interface Entry {
    data class Head(val title: String, val letter: Char?) : Entry
    data class AppItem(val app: AppEntry) : Entry
    data class Tool(val id: String) : Entry
    data class Grid(val apps: List<AppEntry>) : Entry
    object Empty : Entry
}

private fun entryKey(entry: Entry): String = when (entry) {
    is Entry.Head -> "h:" + entry.title
    is Entry.AppItem -> entry.app.key
    is Entry.Tool -> "t:" + entry.id
    Entry.Empty -> "empty"
    is Entry.Grid -> "g:" + entry.apps.first().key
}

/** Icon aur letters ka left margin (Niagara ki list jaisa). */
val ListPad = 46.dp

/** Drawer ki poori list: header, letter sections aur neeche ki "Mist Launcher" rows. */
private fun buildEntries(list: List<AppEntry>, hiddenView: Boolean, focusMode: Boolean): List<Entry> =
    buildList {
        if (hiddenView) {
            add(Entry.Head("Hidden apps", null))
        } else if (focusMode) {
            add(Entry.Head("Focus", null))
        }
        if (list.isEmpty()) add(Entry.Empty)
        var current: Char? = null
        list.forEach { app ->
            val bucket = bucketOf(app.label)
            if (bucket != current) {
                current = bucket
                add(Entry.Head(bucket.toString(), bucket))
            }
            add(Entry.AppItem(app))
        }
        add(Entry.Head("Mist Launcher", null))
        // Neeche sirf 3 options; baaki sab kuch Mist settings mein.
        listOf("dots", "music", "settings").forEach { add(Entry.Tool(it)) }
    }

@Composable
fun DrawerScreen(state: LauncherState, onLaunch: (AppEntry) -> Unit) {
    // Spatial UI / Free 2D Canvas ka apna layout (DrawerSpatial.kt).
    if (state.drawerStyle >= DRAWER_SPATIAL) {
        SpatialDrawerHost(state, onLaunch)
        return
    }

    val theme = LocalTheme.current
    val notifs = NotificationStore.byPackage
    val list = state.drawerApps
    val letters = state.drawerLetters

    val hiddenView = state.hiddenView
    val focusMode = state.focusMode
    // List sirf tab dobara banti hai jab apps / hidden / focus badle (scroll ya touch par nahi).
    val grid = state.drawerStyle == 2
    val entries = remember(list, hiddenView, focusMode, grid) {
        val base = buildEntries(list, hiddenView, focusMode)
        if (grid) toGrid(base) else base
    }
    val railOn = state.railDrawer && letters.size > 1

    val listState = rememberLazyListState()
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val density = LocalDensity.current
    val fadePx = with(density) { (topInset + 48.dp).toPx() }
    val closeThresholdPx = with(density) { 110.dp.toPx() }

    LaunchedEffect(state.focusMode, state.hiddenView) { listState.scrollToItem(0) }

    // Rail par ungli ke hisaab se list scroll karo (home ke rail se shuru hui ungli bhi yahi chalati hai).
    val scrub = state.scrubLetter
    // Ungli jis section par hai wahi full brightness mein; baaki halke fade. Star = sabse upar ka section.
    val activeLetter: Char? = when {
        scrub == null -> null
        scrub == RAIL_STAR -> letters.firstOrNull()
        else -> scrub
    }
    LaunchedEffect(scrub) {
        if (scrub == null) return@LaunchedEffect
        if (scrub == RAIL_STAR) {
            listState.scrollToItem(0)
        } else {
            val index = entries.indexOfFirst { it is Entry.Head && it.letter == scrub }
            if (index >= 0) listState.scrollToItem(index)
        }
    }

    // List ke top par ruk kar neeche kheenchne se drawer band.
    val closeConnection = remember(closeThresholdPx) {
        object : NestedScrollConnection {
            private var pulled = 0f

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (available.y > 0f) {
                    pulled += available.y
                } else if (consumed.y != 0f) {
                    pulled = 0f
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val close = pulled > closeThresholdPx
                pulled = 0f
                if (close) state.closeAll()
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                pulled = 0f
                return Velocity.Zero
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(theme.listScrim)
            // Peeche ka home touch na le.
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(closeConnection)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    // Status bar ke paas items halke fade-out.
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color.Transparent,
                            1f to Color.Black,
                            startY = 0f,
                            endY = fadePx
                        ),
                        size = Size(size.width, fadePx),
                        blendMode = BlendMode.DstIn
                    )
                },
            contentPadding = PaddingValues(
                top = topInset + 72.dp,
                bottom = bottomInset + 24.dp,
                end = if (railOn) 64.dp else 24.dp
            )
        ) {
            items(entries, key = { entryKey(it) }) { entry ->
                val entryLetter: Char? = when (entry) {
                    is Entry.Head -> entry.letter
                    is Entry.AppItem -> bucketOf(entry.app.label)
                    is Entry.Grid -> bucketOf(entry.apps.first().label)
                    else -> null
                }
                val faded = scrub != null && entryLetter != activeLetter
                val fade by animateFloatAsState(targetValue = if (faded) 0.22f else 1f)

                Box(Modifier.alpha(fade)) {
                    when (entry) {
                        is Entry.Head -> SectionHead(entry.title)

                        is Entry.Grid -> GridRow(
                            apps = entry.apps,
                            dot = { state.showDots && notifs.containsKey(it.packageName) },
                            onClick = onLaunch,
                            onLongClick = { state.sheetApp = it }
                        )

                        is Entry.AppItem -> AppRow(
                            showIcon = state.drawerStyle != 1,
                            app = entry.app,
                            dot = state.showDots && notifs.containsKey(entry.app.packageName),
                            dotCount = if (state.extras.notifCounts) notifs[entry.app.packageName]?.size ?: 0 else 0,
                            onClick = { onLaunch(entry.app) },
                            onLongClick = { state.sheetApp = entry.app }
                        )

                        Entry.Empty -> MistText(
                            text = if (state.focusMode && !state.hiddenView) {
                                "Focus mode is on.\nPin apps or add them to a folder\nto see them here."
                            } else {
                                "No apps here"
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = ListPad, vertical = 24.dp),
                            style = TextStyle(
                                color = theme.faint,
                                fontSize = 16.sp,
                                lineHeight = 24.sp,
                                textAlign = TextAlign.Start
                            )
                        )

                        is Entry.Tool -> when (entry.id) {
                            "dots" -> ToolRow("Notification dots", onOff(state.showDots), Glyph.DOTS) {
                                state.updateShowDots(!state.showDots)
                            }

                            "music" -> ToolRow("Music on headphones", onOff(state.plugAndPlay), Glyph.MUSIC) {
                                state.updatePlugAndPlay(!state.plugAndPlay)
                            }

                            else -> ToolRow("Mist settings", null, Glyph.SETTINGS) {
                                state.openSettings()
                            }
                        }
                    }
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
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .statusBarsPadding()
                    .fillMaxHeight()
                    .padding(bottom = 124.dp)
                    .width(52.dp)
            )
        }

        // Search ka safed gol button (thumb ke paas).
        Pressable(
            onClick = { state.openSearch() },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 56.dp, bottom = 28.dp)
        ) { pressed ->
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .shadow(6.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color(0xFFF4F4F4))
                    .alpha(if (pressed) 0.8f else 1f),
                contentAlignment = Alignment.Center
            ) {
                GlyphIcon(Glyph.SEARCH, Color(0xFF3A3C42), Modifier.size(26.dp))
            }
        }
    }
}

private fun onOff(value: Boolean): String = if (value) "On" else "Off"

/** Bold section header: letter (A, B, C...) ya "Mist Launcher". */
@Composable
private fun SectionHead(title: String) {
    val theme = LocalTheme.current
    MistText(
        text = title,
        modifier = Modifier.padding(start = ListPad, top = 22.dp, bottom = 2.dp),
        style = TextStyle(
            color = theme.text,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            shadow = theme.shadow
        )
    )
}

/** Neeche ke section ki row: grey squircle icon + title + chhota subtitle. */
@Composable
private fun ToolRow(title: String, subtitle: String?, glyph: Glyph, onClick: () -> Unit) {
    val theme = LocalTheme.current
    Pressable(onClick = onClick, modifier = Modifier.fillMaxWidth()) { pressed ->
        Row(
            Modifier
                .padding(horizontal = ListPad, vertical = 9.dp)
                .alpha(if (pressed) 0.5f else 1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(Color(0xFFC9CBD0)),
                contentAlignment = Alignment.Center
            ) {
                GlyphIcon(glyph, Color(0xFF2A2D34), Modifier.size(22.dp))
            }
            Spacer(Modifier.width(22.dp))
            Column {
                MistText(
                    text = title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        color = theme.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        shadow = theme.shadow
                    )
                )
                if (subtitle != null) {
                    MistText(
                        text = subtitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            color = theme.dim,
                            fontSize = 13.sp,
                            shadow = theme.shadow
                        )
                    )
                }
            }
        }
    }
}

/**
 * Drawer, search aur folders teeno mein use hone wali app row.
 * `dot` = notification dot, `subtitle` = naam ke neeche chhota text.
 */
@Composable
fun AppRow(
    app: AppEntry,
    dot: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    subtitle: String? = null,
    showIcon: Boolean = true,
    dotCount: Int = 0
) {
    val theme = LocalTheme.current
    val textScale = LocalTextScale.current
    Pressable(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier.fillMaxWidth()
    ) { pressed ->
        Row(
            Modifier
                .padding(horizontal = ListPad, vertical = 9.dp)
                .alpha(if (pressed) 0.5f else 1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Icon look (Original / Monochrome / Monogram / Duotone) ya Text only: sirf naam.
            if (showIcon && LocalIconStyle.current.look != LOOK_TEXT) {
                AppIcon(app, 34.dp)
                Spacer(Modifier.width(22.dp))
            }
            Column(Modifier.weight(1f, fill = false)) {
                MistText(
                    text = app.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        color = theme.text,
                        fontSize = (17f * textScale).sp,
                        fontWeight = FontWeight.Medium,
                        shadow = theme.shadow
                    )
                )
                if (subtitle != null) {
                    MistText(
                        text = subtitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            color = theme.dim,
                            fontSize = (13f * textScale).sp,
                            shadow = theme.shadow
                        )
                    )
                }
            }
            if (dot) {
                Spacer(Modifier.width(10.dp))
                if (dotCount > 1) {
                    // Ek se zyada notification ho to dot ki jagah ginti.
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(theme.accent)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        MistText(
                            text = if (dotCount > 99) "99+" else dotCount.toString(),
                            style = TextStyle(
                                color = theme.onAccent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                } else {
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(theme.accent)
                    )
                }
            }
        }
    }
}

private const val GRID_COLS = 4

private fun toGrid(entries: List<Entry>): List<Entry> = buildList {
    val row = ArrayList<AppEntry>()
    fun flush() {
        if (row.isNotEmpty()) add(Entry.Grid(row.toList()))
        row.clear()
    }
    entries.forEach { e ->
        if (e is Entry.AppItem) {
            row.add(e.app)
            if (row.size == GRID_COLS) flush()
        } else {
            flush()
            add(e)
        }
    }
    flush()
}

@Composable
private fun GridRow(
    apps: List<AppEntry>,
    dot: (AppEntry) -> Boolean,
    onClick: (AppEntry) -> Unit,
    onLongClick: (AppEntry) -> Unit
) {
    val theme = LocalTheme.current
    val textScale = LocalTextScale.current
    Row(Modifier.fillMaxWidth().padding(start = 24.dp)) {
        apps.forEach { app ->
            Pressable(
                onClick = { onClick(app) },
                onLongClick = { onLongClick(app) },
                modifier = Modifier.weight(1f)
            ) { pressed ->
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 10.dp).alpha(if (pressed) 0.5f else 1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (LocalIconStyle.current.look != LOOK_TEXT) {
                        AppIcon(app, 48.dp)
                        Spacer(Modifier.height(6.dp))
                    }
                    if (Zen.labelMode != 2 || LocalIconStyle.current.look == LOOK_TEXT) {
                        MistText(
                            text = app.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                color = if (dot(app)) theme.accent else theme.text,
                                fontSize = (12f * textScale * Zen.labelScale()).sp,
                                shadow = theme.shadow
                            )
                        )
                    }
                }
            }
        }
        repeat(GRID_COLS - apps.size) { Spacer(Modifier.weight(1f)) }
    }
}
