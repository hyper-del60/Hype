package com.mist.launcher

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val HEADSET_TYPES = setOf(
    AudioDeviceInfo.TYPE_WIRED_HEADSET,
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
    AudioDeviceInfo.TYPE_USB_HEADSET
)

private fun hasHeadphones(audio: AudioManager): Boolean =
    audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in HEADSET_TYPES }

@Composable
fun LauncherRoot(state: LauncherState) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val theme = Themes[state.activeThemeIndex.coerceIn(0, Themes.lastIndex)]

    LaunchedEffect(Unit) { state.refresh() }

    // Monochrome / Duotone icons background mein bante hain (jab look ya app list badle).
    LaunchedEffect(state.apps, state.iconLook, state.drawerLook) { state.ensureStyled() }

    // Chuna hua font (assets/fonts se) aur icon look poore launcher mein.
    val fontIndex = state.fontIndex.coerceIn(0, MistFonts.lastIndex)
    val resolvedFont = remember(fontIndex) {
        ResolvedFont(MistFonts[fontIndex], loadFontFamily(context, MistFonts[fontIndex]))
    }
    val iconStyle = remember(state.iconLook, state.styledIcons) {
        IconStyle(state.iconLook, state.styledIcons)
    }

    // App install / uninstall / update par list refresh.
    DisposableEffect(context) {
        var pending: Job? = null
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                // Update ke time kai broadcast ek saath aate hain: ek hi baar refresh.
                pending?.cancel()
                pending = scope.launch {
                    delay(400)
                    state.refresh()
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        onDispose {
            pending?.cancel()
            context.unregisterReceiver(receiver)
        }
    }

    // Plug and Play: earphones / Bluetooth connect ya disconnect hone par pata chalta hai.
    DisposableEffect(context) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val update = { state.headphones = hasHeadphones(audio) }
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                update()
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                update()
            }
        }
        update()
        audio.registerAudioDeviceCallback(callback, null)
        onDispose { audio.unregisterAudioDeviceCallback(callback) }
    }

    // Light themes mein status bar ke icons dark.
    SideEffect {
        val window = (view.context as? Activity)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = theme.darkIcons
            controller.isAppearanceLightNavigationBars = theme.darkIcons
        }
    }

    LaunchedEffect(state.drawerOpen) {
        if (!state.drawerOpen) focusManager.clearFocus()
    }

    // Focus schedule ke liye: har kuch second mein abhi ka time update.
    LaunchedEffect(Unit) {
        while (true) {
            state.extras.tick()
            Zen.tick()
            kotlinx.coroutines.delay(20_000L)
        }
    }

    LaunchedEffect(WebLinks.version) { state.refresh() }

    // Launcher kabhi back se band nahi hona chahiye.
    BackHandler { state.back() }

    val launchApp: (AppEntry) -> Unit = { app -> state.requestLaunch(app) }

    // Drawer ya search khulne par home ka text halka hokar chhup jaata hai.
    val homeAlpha by animateFloatAsState(
        targetValue = if (state.drawerOpen || state.searchOpen) 0f else 1f
    )

    // Search / folders / settings drawer ke upar khulte hain: tab drawer ki list chhup jaati hai,
    // warna dono ke icons aur naam aapas mein mix ho jaate the. Band hote hi drawer wapas aata hai.
    val drawerAlpha by animateFloatAsState(
        targetValue = if (state.searchOpen || state.foldersOpen || state.settingsOpen) 0f else 1f,
        animationSpec = tween(90)
    )

    CompositionLocalProvider(
        LocalTheme provides theme,
        LocalMistFont provides resolvedFont,
        LocalIconStyle provides iconStyle,
        LocalIconScale provides state.iconScale,
        LocalTextScale provides state.textScale
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().alpha(homeAlpha)) {
                if (state.spatialHome > 0) SpatialHome(state, launchApp)
                else if (state.homeOnly) HomeOnly(state, launchApp)
                else HomeScreen(state = state, onLaunch = launchApp)
            }

            AnimatedVisibility(
                visible = state.drawerOpen,
                enter = slideInVertically(initialOffsetY = { it / 3 }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it / 3 }) + fadeOut()
            ) {
                Box(Modifier.fillMaxSize().alpha(drawerAlpha)) {
                    DrawerScales(state) { DrawerScreen(state = state, onLaunch = launchApp) }
                }
            }

            AnimatedVisibility(
                visible = state.searchOpen,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                DrawerScales(state) { SearchScreen(state = state, onLaunch = launchApp) }
            }

            AnimatedVisibility(
                visible = state.foldersOpen,
                enter = slideInHorizontally(initialOffsetX = { -it / 3 }) + fadeIn(),
                exit = slideOutHorizontally(targetOffsetX = { -it / 3 }) + fadeOut()
            ) {
                DrawerScales(state) { FoldersScreen(state = state, onLaunch = launchApp) }
            }

            AnimatedVisibility(
                visible = state.settingsOpen,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                SettingsScreen(state = state)
            }

            state.sheetApp?.let { app ->
                val shortcuts = remember(app.key, state.extras.shortcutsOn) {
                    if (state.extras.shortcutsOn) Shortcuts.forApp(context, app.packageName) else emptyList()
                }
                ActionSheet(
                    app = app,
                    pinned = app.key in state.pinnedKeys,
                    hidden = app.key in state.hiddenKeys,
                    folders = state.folders,
                    onPin = {
                        if (!state.togglePin(app)) {
                            Toast.makeText(
                                context,
                                "Home pe max ${state.homeLimit} apps",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        state.sheetApp = null
                    },
                    onMove = if (app.key in state.pinnedKeys) ({ state.startHomeMove() }) else null,
                    onHide = {
                        state.toggleHidden(app)
                        state.sheetApp = null
                    },
                    onFolder = { folder ->
                        state.toggleInFolder(folder.id, app)
                        state.sheetApp = null
                    },
                    onInfo = {
                        Actions.appInfo(context, app.packageName)
                        state.sheetApp = null
                    },
                    onUninstall = {
                        if (app.packageName == WEB_PKG) WebLinks.remove(context, app.activityName)
                        else Actions.uninstall(context, app.packageName)
                        state.sheetApp = null
                    },
                    onDismiss = { state.sheetApp = null },
                    shortcuts = shortcuts,
                    onShortcut = { info ->
                        Shortcuts.start(context, info)
                        state.closeAll()
                    },
                    limitLabel = state.extras.limitLabel(app.packageName, state.usageLimitMin),
                    onLimit = {
                        if (state.usageAccess) {
                            state.extras.cycleLimit(app.packageName)
                        } else {
                            Toast.makeText(
                                context,
                                "Grant usage access in Settings first",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                )
            }

            state.breakerApp?.let { app ->
                BreakerSheet(
                    app = app,
                    minutes = state.breakerMinutes,
                    onBreak = { state.breakerApp = null },
                    onOpen = { state.openApp(app) }
                )
            }
        }
    }
}

/** Drawer, search aur folders ke icons / app naam ka size (home se alag, Settings > Icon & app size). */
@Composable
internal fun DrawerScales(state: LauncherState, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalIconScale provides state.drawerIconScale,
        LocalTextScale provides state.drawerTextScale,
        content = { DrawerIconStyle(state, content) }
    )
}
