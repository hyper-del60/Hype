package com.mist.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Niagara jaisi search screen: upar pill search bar (3-dot menu ke saath),
 * neeche recently installed apps, bottom-right mein keyboard ka gol button.
 */
@Composable
fun SearchScreen(state: LauncherState, onLaunch: (AppEntry) -> Unit) {
    // Canvas style hamesha dark glass, chahe launcher theme koi bhi ho.
    val theme = if (state.canvasSearch) Themes[0] else LocalTheme.current
    CompositionLocalProvider(LocalTheme provides theme) { SearchContent(state, onLaunch) }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SearchContent(state: LauncherState, onLaunch: (AppEntry) -> Unit) {
    val theme = LocalTheme.current
    val notifs = NotificationStore.byPackage
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val imeVisible = WindowInsets.ime.getBottom(density) > 0

    val query = state.query.trim()
    val apps = state.apps
    val hidden = state.hiddenKeys
    val recent = state.recentApps
    // Filter + sort sirf tab jab text / apps / hidden badle (keyboard ke animation par nahi).
    val results: List<AppEntry> = remember(query, apps, hidden, recent) {
        if (query.isEmpty()) {
            recent
        } else {
            apps
                .filter { it.key !in hidden && it.label.contains(query, ignoreCase = true) }
                .sortedWith(
                    compareBy<AppEntry>(
                        { !it.label.startsWith(query, ignoreCase = true) },
                        { it.label.lowercase() }
                    )
                )
        }
    }

    // Extra results: calculator, contacts, web (Settings > Search).
    val context = LocalContext.current
    val extras = state.extras
    val mathResult: String? = remember(query, extras.searchMath) {
        if (extras.searchMath) QuickMath.eval(query) else null
    }
    val contacts: List<ContactHit> = remember(query, extras.searchContacts, extras.contactsGranted) {
        if (extras.searchContacts && extras.contactsGranted && query.length >= 2) {
            ContactSearch.find(context, query)
        } else {
            emptyList()
        }
    }

    // Search khaali ho to sabse zyada khole gaye apps (kam se kam 2 baar).
    val frequent: List<AppEntry> = remember(query, apps, hidden, extras.frequentOn) {
        if (query.isNotEmpty() || !extras.frequentOn) {
            emptyList()
        } else {
            val byKey = apps.associateBy { it.key }
            extras.frequentKeys(8).mapNotNull { byKey[it] }.filter { it.key !in hidden }.take(5)
        }
    }
    val shownResults: List<AppEntry> = remember(results, frequent) {
        if (frequent.isEmpty()) results else results.filter { r -> frequent.none { it.key == r.key } }
    }

    val smart: List<SmartRow> = remember(
        query, extras.searchPhone, extras.searchUnits, extras.searchTimer, extras.searchSettings
    ) {
        SmartSearch.rows(context, query, extras)
    }

    DisposableEffect(Unit) {
        onDispose { keyboard?.hide() }
    }

    val canvas = state.canvasSearch
    val pillColor = if (canvas) Color(0x1AFFFFFF) else if (theme.darkIcons) Color(0xCCFFFFFF) else Color(0xCC1E1F22)

    Box(
        Modifier
            .fillMaxSize()
            .background(if (canvas) Color.Transparent else theme.listScrim)
            // Peeche ka home / drawer touch na le.
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        if (canvas) SearchBackdrop()
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 22.dp, vertical = 14.dp)
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(CircleShape)
                    .background(pillColor)
                    .border(1.dp, Color.White.copy(alpha = if (canvas) 0.16f else 0f), CircleShape)
                    .padding(start = 26.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BasicTextField(
                    value = state.query,
                    onValueChange = { state.query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = theme.text, fontSize = 17.sp).withFont(),
                    cursorBrush = SolidColor(theme.text),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(
                        onGo = { results.firstOrNull()?.let { onLaunch(it) } }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focus),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (state.query.isEmpty()) {
                                MistText(
                                    text = "Search apps",
                                    style = TextStyle(color = theme.faint, fontSize = 17.sp)
                                )
                            }
                            inner()
                        }
                    }
                )
                Pressable(onClick = { state.openSettings() }) { pressed ->
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .alpha(if (pressed) 0.5f else 1f),
                        contentAlignment = Alignment.Center
                    ) {
                        GlyphIcon(Glyph.MORE, theme.text, Modifier.size(24.dp))
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .then(if (canvas) Modifier.heightIn(max = 220.dp) else Modifier.weight(1f))
                    .fillMaxWidth(),
                contentPadding = PaddingValues(top = if (canvas) 0.dp else 22.dp, bottom = if (canvas) 8.dp else 96.dp)
            ) {
                if (query.isEmpty()) {
                    item(key = "zen-quick") { QuickActionsPanel(state = state, onLaunch = onLaunch) }
                }
                if (query.isEmpty() && extras.clipboardRow) {
                    item(key = "x-clip") {
                        QuickRow(
                            title = "Search your clipboard",
                            subtitle = "Tap to paste what you copied",
                            onClick = {
                                val text = Quick.readClipboard(context)
                                if (text != null) state.query = text
                            }
                        )
                    }
                }
                items(if (canvas) emptyList() else frequent, key = { "x-freq-" + it.key }) { app ->
                    AppRow(
                        app = app,
                        dot = state.showDots && notifs.containsKey(app.packageName),
                        dotCount = if (extras.notifCounts) notifs[app.packageName]?.size ?: 0 else 0,
                        onClick = { onLaunch(app) },
                        onLongClick = { state.sheetApp = app },
                        subtitle = "Often used"
                    )
                }
                if (mathResult != null) {
                    item(key = "x-math") {
                        QuickRow(
                            title = "= $mathResult",
                            subtitle = "Tap to copy",
                            onClick = { Quick.copy(context, mathResult) }
                        )
                    }
                }
                items(smart, key = { it.key }) { row ->
                    QuickRow(
                        title = row.title,
                        subtitle = row.subtitle,
                        onClick = row.primary,
                        actions = row.actions
                    )
                }
                items(contacts, key = { "x-contact-" + it.name + it.number }) { hit ->
                    QuickRow(
                        title = hit.name,
                        subtitle = hit.number,
                        onClick = { Quick.dial(context, hit.number) },
                        actions = listOf(
                            "SMS" to { Quick.sms(context, hit.number) },
                            "WhatsApp" to { Quick.whatsApp(context, hit.number) }
                        )
                    )
                }
                items(if (canvas) emptyList() else shownResults, key = { it.key }) { app ->
                    AppRow(
                        app = app,
                        dot = state.showDots && notifs.containsKey(app.packageName),
                        dotCount = if (extras.notifCounts) notifs[app.packageName]?.size ?: 0 else 0,
                        onClick = { onLaunch(app) },
                        onLongClick = { state.sheetApp = app },
                        subtitle = if (query.isEmpty()) "Recently installed" else null
                    )
                }
                if (query.isNotEmpty() && extras.searchWeb) {
                    item(key = "x-web") {
                        QuickRow(
                            title = "Search the web",
                            subtitle = "\u201C" + query + "\u201D",
                            onClick = { Quick.web(context, query) }
                        )
                    }
                }
                if (results.isEmpty() && mathResult == null && contacts.isEmpty() && smart.isEmpty()) {
                    item {
                        MistText(
                            text = if (query.isEmpty()) "Nothing here yet" else "No apps found",
                            modifier = Modifier.padding(horizontal = ListPad, vertical = 12.dp),
                            style = TextStyle(color = theme.faint, fontSize = 16.sp)
                        )
                    }
                }
            }
            if (canvas) {
                // Apps floating tiles: khaali search mein saare apps, likhne par sirf match.
                val tiles = remember(results, frequent, apps, hidden, query) {
                    if (query.isNotEmpty()) results
                    else (frequent + apps.filter { it.key !in hidden }.sortedBy { it.label.lowercase() }).distinctBy { it.key }
                }
                SearchCanvas(state, tiles, onLaunch, Modifier.weight(1f).fillMaxWidth())
            }
        }

        // Keyboard ka gol button: dabane par keyboard khulta / band hota hai.
        Pressable(
            onClick = {
                if (imeVisible) {
                    keyboard?.hide()
                    focusManager.clearFocus()
                } else {
                    runCatching { focus.requestFocus() }
                    keyboard?.show()
                }
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .imePadding()
                .padding(end = 56.dp, bottom = 28.dp)
        ) { pressed ->
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .shadow(6.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color(0xFFD9D9DC))
                    .alpha(if (pressed) 0.8f else 1f),
                contentAlignment = Alignment.Center
            ) {
                GlyphIcon(Glyph.KEYBOARD, Color(0xFF2B2D33), Modifier.size(28.dp))
            }
        }
    }
}
