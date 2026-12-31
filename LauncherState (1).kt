package com.mist.launcher

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class AppEntry(
    val label: String,
    val packageName: String,
    val activityName: String,
    val icon: ImageBitmap?,
    val installTime: Long = 0L
) {
    val key: String get() = "$packageName/$activityName"
}

data class Folder(val id: String, val name: String, val keys: List<String>)

class LauncherState(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("mist_launcher", Context.MODE_PRIVATE)

    /** Naye features ki settings: shortcuts, search extras, per-app limit, focus schedule, locks (Extras.kt). */
    val extras = ExtraSettings(appContext, prefs)

    init {
        Zen.init(appContext)
    }

    /** MainActivity set karti hai: fingerprint / screen-lock poochne ka kaam (title, sahi hone par kya karna hai). */
    var authHandler: ((String, () -> Unit) -> Unit)? = null

    /** Auth chahiye to pooch kar, warna seedha onOk. */
    fun withAuth(title: String, onOk: () -> Unit) {
        val handler = authHandler
        if (handler == null) onOk() else handler(title, onOk)
    }

    fun backupJson(): String = Backup.toJson(prefs)

    fun restoreBackup(text: String): Int = Backup.restore(prefs, text)

    // ---- apps, pinned, hidden, folders ----

    var apps by mutableStateOf<List<AppEntry>>(emptyList())
        private set

    var pinnedKeys by mutableStateOf(readPinned())
        private set

    var hiddenKeys by mutableStateOf(readHidden())
        private set

    var folders by mutableStateOf(readFolders())
        private set

    // ---- settings ----

    var themeIndex by mutableIntStateOf(prefs.getInt(KEY_THEME, 0).coerceIn(0, Themes.lastIndex))
        private set

    /** Jo theme abhi dikhna chahiye (Settings > Appearance > Auto theme ke hisaab se). */
    val activeThemeIndex: Int
        get() = extras.activeTheme(themeIndex, Themes.size)

    var showDots by mutableStateOf(prefs.getBoolean(KEY_DOTS, true))
        private set

    var plugAndPlay by mutableStateOf(prefs.getBoolean(KEY_PNP, true))
        private set

    var usageLimitMin by mutableIntStateOf(prefs.getInt(KEY_LIMIT, 0))
        private set

    var focusManual by mutableStateOf(prefs.getBoolean(KEY_FOCUS, false))
        private set

    /** Focus tab on hai jab haath se on ho ya schedule ki window chal rahi ho (Settings > Focus). */
    val focusMode: Boolean
        get() = focusManual || extras.scheduleActive || Zen.active

    var dimLevel by mutableIntStateOf(prefs.getInt(KEY_DIM, 0).coerceIn(0, 2))
        private set

    var textSizeLevel by mutableIntStateOf(prefs.getInt(KEY_TEXT, 1).coerceIn(0, 2))
        private set

    /** true = home par neeche swipe se search, false = notification shade. */
    var swipeDownSearch by mutableStateOf(prefs.getBoolean(KEY_SWIPE, true))
        private set

    /** Home ke pinned apps: HOME_NAMES (sirf naam), HOME_ICON_SIDE (icon + naam), HOME_ICON_ABOVE (icon ke neeche naam). */
    var homeStyle by mutableIntStateOf(prefs.getInt(KEY_HOME_STYLE, HOME_NAMES).coerceIn(0, 2))
        private set

    /** Icon wale home par apps ki jagah: HOME_ALIGN_CENTER (beech mein) ya HOME_ALIGN_LEFT (left edge ke paas). */
    var homeAlign by mutableIntStateOf(prefs.getInt(KEY_HOME_ALIGN, HOME_ALIGN_CENTER).coerceIn(0, 1))
        private set

    /** CLOCK_MINIMAL ... CLOCK_CARD (neeche companion mein). */
    var clockStyle by mutableIntStateOf(prefs.getInt(KEY_CLOCK, CLOCK_CLASSIC).coerceIn(0, CLOCK_COUNT - 1))
        private set

    /** LOOK_ORIGINAL ... LOOK_GLASS (IconStyler.kt). */
    var iconLook by mutableIntStateOf(prefs.getInt(KEY_LOOK, LOOK_ORIGINAL).coerceIn(0, LOOK_COUNT - 1))
        private set

    /** App icons ka size (1.0 = normal). */
    var iconScale by mutableFloatStateOf(prefs.getFloat(KEY_ICON_SCALE, 1f).coerceIn(ICON_SCALE_MIN, ICON_SCALE_MAX))
        private set

    /** App naam / text ka size (1.0 = normal). */
    var textScale by mutableFloatStateOf(prefs.getFloat(KEY_TEXT_SCALE, 1f).coerceIn(TEXT_SCALE_MIN, TEXT_SCALE_MAX))
        private set

    // iconScale / textScale ab sirf HOME ke liye hain. Drawer, search aur folders ke liye alag size neeche hai.
    // Pehli baar purani (common) value se shuru hota hai, taaki look na badle.

    /** App drawer / search / folders ke icons ka size (1.0 = normal). */
    var drawerIconScale by mutableFloatStateOf(
        prefs.getFloat(KEY_DRAWER_ICON_SCALE, prefs.getFloat(KEY_ICON_SCALE, 1f)).coerceIn(ICON_SCALE_MIN, ICON_SCALE_MAX)
    )
        private set

    /** App drawer / search / folders ke app naam ka size (1.0 = normal). */
    var drawerTextScale by mutableFloatStateOf(
        prefs.getFloat(KEY_DRAWER_TEXT_SCALE, prefs.getFloat(KEY_TEXT_SCALE, 1f)).coerceIn(TEXT_SCALE_MIN, TEXT_SCALE_MAX)
    )
        private set

    // ---- home par folder tiles (glass) ----

    /** Folders ko home par glass tiles ki tarah dikhao. */
    var tilesOn by mutableStateOf(prefs.getBoolean(KEY_TILES_ON, false))
        private set

    /** TILE_PILL / TILE_ROUNDED / TILE_ANGLED / TILE_SQUARE. */
    var tileShape by mutableIntStateOf(prefs.getInt(KEY_TILE_SHAPE, TILE_PILL).coerceIn(0, TILE_SHAPE_COUNT - 1))
        private set

    /** Tile + uske icons + text ka size (1.0 = normal). */
    var tileScale by mutableFloatStateOf(prefs.getFloat(KEY_TILE_SCALE, 1f).coerceIn(TILE_SCALE_MIN, TILE_SCALE_MAX))
        private set

    /** 0 Clear, 1 Soft, 2 Frosted, 3 Solid. */
    var tileGlass by mutableIntStateOf(prefs.getInt(KEY_TILE_GLASS, 1).coerceIn(0, 3))
        private set

    var tileBorder by mutableStateOf(prefs.getBoolean(KEY_TILE_BORDER, true))
        private set

    var tileTitle by mutableStateOf(prefs.getBoolean(KEY_TILE_TITLE, true))
        private set

    var tileNames by mutableStateOf(prefs.getBoolean(KEY_TILE_NAMES, true))
        private set

    /** Home par kitne tiles (1..3). */
    var tileCount by mutableIntStateOf(prefs.getInt(KEY_TILE_COUNT, 2).coerceIn(1, 3))
        private set

    /** Ek tile mein kitne apps ek line mein (3..5). */
    var tileCols by mutableIntStateOf(prefs.getInt(KEY_TILE_COLS, 3).coerceIn(3, 5))
        private set

    /** true = tiles clock ke neeche (upar), false = home ke bilkul neeche. */
    var tileTop by mutableStateOf(prefs.getBoolean(KEY_TILE_TOP, false))
        private set

    /** MistFonts ka index. */
    var fontIndex by mutableIntStateOf(prefs.getInt(KEY_FONT, 0).coerceIn(0, MistFonts.lastIndex))
        private set

    /** A-Z wave rail home screen par dikhe ya nahi (pehli baar: sirf icon-style home par). */
    var railHome by mutableStateOf(
        prefs.getBoolean(KEY_RAIL_HOME, prefs.getInt(KEY_HOME_STYLE, HOME_NAMES) != HOME_NAMES)
    )
        private set

    /** A-Z wave rail app drawer mein dikhe ya nahi. */
    var railDrawer by mutableStateOf(prefs.getBoolean(KEY_RAIL_DRAWER, true))
        private set

    /** Home ke widgets (clock, focus timer, stats, weather, music...): setting, design, size, jagah (Widgets.kt). */
    val widgets = WidgetStore(prefs)

    val sw = FeatureSwitches(prefs)

    var drawerLook by mutableIntStateOf(
        prefs.getInt("drawer_look", prefs.getInt(KEY_LOOK, LOOK_ORIGINAL)).coerceIn(0, LOOK_COUNT - 1)
    )
        private set

    var drawerStyle by mutableIntStateOf(prefs.getInt("drawer_style", 0).coerceIn(0, 4))
        private set

    // 0 = normal home, 1 = Hybrid, 2 = Free 2D Canvas
    var spatialHome by mutableIntStateOf(prefs.getInt("spatial_home", 0).coerceIn(0, 2))
        private set
    var spatialDepth by mutableStateOf(prefs.getFloat("spatial_depth", 0.5f))
        private set
    var spatialIcons by mutableStateOf(prefs.getBoolean("spatial_icons", true))
        private set
    var spatialGyro by mutableStateOf(prefs.getBoolean("spatial_gyro", false))
        private set
    var spatialDrawer by mutableStateOf(prefs.getBoolean("spatial_drawer", true))
        private set
    // bit 1 = Apps, 2 = Search, 4 = Settings button. Default sab OFF.
    var spatialButtons by mutableIntStateOf(prefs.getInt("spatial_buttons", 0))
        private set
    var homeOnly by mutableStateOf(prefs.getBoolean("home_only", false))
        private set
    var appsTick by mutableIntStateOf(0)
        private set
    fun updateHomeOnly(value: Boolean) {
        homeOnly = value
        drawerOpen = false
        prefs.edit().putBoolean("home_only", value).apply()
    }
    var canvasSearch by mutableStateOf(prefs.getBoolean("canvas_search", false))
        private set
    fun updateCanvasSearch(value: Boolean) {
        canvasSearch = value
        prefs.edit().putBoolean("canvas_search", value).apply()
    }
    var homeTick by mutableIntStateOf(0)
        private set

    fun applySpatial(mode: Int, depth: Float, icons: Boolean, gyro: Boolean, withDrawer: Boolean, buttons: Int) {
        // Drawer style sirf mode badalne par badlo, taaki aapki baad ki pasand bani rahe.
        val changed = mode != spatialHome || withDrawer != spatialDrawer
        spatialDrawer = withDrawer
        spatialButtons = buttons
        prefs.edit().putBoolean("spatial_drawer", withDrawer).putInt("spatial_buttons", buttons).apply()
        spatialGyro = gyro
        prefs.edit().putBoolean("spatial_gyro", gyro).apply()
        spatialHome = mode
        spatialDepth = depth
        spatialIcons = icons
        prefs.edit().putInt("spatial_home", mode).putFloat("spatial_depth", depth)
            .putBoolean("spatial_icons", icons).apply()
        if (changed) {
            if (mode > 0 && withDrawer) {
                // Purana drawer style yaad rakho, taaki wapas laya ja sake.
                if (!prefs.contains("drawer_before") && drawerStyle < DRAWER_SPATIAL) {
                    prefs.edit().putInt("drawer_before", drawerStyle).apply()
                }
                updateDrawerStyle(if (mode == 1) DRAWER_SPATIAL else DRAWER_CANVAS)
                if (mode == 1) updateRailDrawer(true)
            } else if (prefs.contains("drawer_before")) {
                if (drawerStyle >= DRAWER_SPATIAL) updateDrawerStyle(prefs.getInt("drawer_before", 0))
                prefs.edit().remove("drawer_before").apply()
            }
        }
        closeAll()
    }

    fun updateDrawerLook(look: Int) {
        drawerLook = look.coerceIn(0, LOOK_COUNT - 1)
        prefs.edit().putInt("drawer_look", drawerLook).apply()
    }

    fun updateDrawerStyle(style: Int) {
        drawerStyle = style.coerceIn(0, 4)
        prefs.edit().putInt("drawer_style", drawerStyle).apply()
    }

    /** Clock ki jagah (dp, screen ke top-left se); -1 = default jagah. */
    var clockX by mutableFloatStateOf(prefs.getFloat(KEY_CLOCK_X, -1f))
        private set

    var clockY by mutableFloatStateOf(prefs.getFloat(KEY_CLOCK_Y, -1f))
        private set

    /** true = clock ko ungli se kahin bhi khiska sakte hain. */
    var clockMoveMode by mutableStateOf(false)
        private set

    /** Home ke apps ki jagah (dp, screen ke top-left se): app key -> (x, y). Jis app ki entry nahi, wo default list mein rehta hai. */
    var appPos by mutableStateOf(readAppPos())
        private set

    /** true = pinned apps ko ungli se kahin bhi khiska sakte hain. */
    var homeMoveMode by mutableStateOf(false)
        private set

    /** Monochrome / Duotone ke bane hue icons: "look:key" -> bitmap. */
    var styledIcons by mutableStateOf<Map<String, ImageBitmap>>(emptyMap())
        private set

    // ---- live state ----

    var headphones by mutableStateOf(false)

    var notifAccess by mutableStateOf(NotifActions.hasAccess(context))
        private set

    var usageAccess by mutableStateOf(Usage.hasAccess(context))
        private set

    // ---- screens ----

    var drawerOpen by mutableStateOf(false)
        private set

    var foldersOpen by mutableStateOf(false)

    var settingsOpen by mutableStateOf(false)

    /** Mist settings ke andar abhi kaun sa page khula hai (null = main hub). */
    var settingsPage by mutableStateOf<String?>(null)

    var query by mutableStateOf("")

    var searchOpen by mutableStateOf(false)

    /** A-Z rail par ungli ab jis letter par hai (home aur drawer dono rail yahi padhte hain). */
    var scrubLetter by mutableStateOf<Char?>(null)

    /** Rail par ungli ki y position (px); -1 = ungli nahi hai. */
    var railTouchY by mutableFloatStateOf(-1f)

    /** Drawer mein sirf hidden apps dikhao. */
    var hiddenView by mutableStateOf(false)

    var sheetApp by mutableStateOf<AppEntry?>(null)

    var breakerApp by mutableStateOf<AppEntry?>(null)

    var breakerMinutes by mutableIntStateOf(0)

    // Ye lists sirf tab dobara banti hain jab apps / pins / hidden / focus badle (har recomposition par nahi).
    val pinnedApps: List<AppEntry> by derivedStateOf {
        val byKey = apps.associateBy { it.key }
        pinnedKeys.mapNotNull { byKey[it] }
    }

    /** Names mode mein 8 pins, icon mode mein sirf 5. */
    val homeLimit: Int
        get() = if (homeStyle == HOME_NAMES) MAX_PINNED else MAX_ICON_PINNED

    /** Home par asal mein dikhne wale pinned apps. */
    val homePinned: List<AppEntry>
        get() = pinnedApps.take(homeLimit)

    /** Drawer ki list: hidden / focus ke hisaab se filter, A-Z sorted, '#' sabse aakhir mein. */
    val drawerApps: List<AppEntry> by derivedStateOf {
        val base = when {
            hiddenView -> apps.filter { it.key in hiddenKeys }
            focusMode -> {
                val keep = pinnedKeys.toSet() + folders.flatMap { it.keys }
                apps.filter { it.key !in hiddenKeys && it.key in keep }
            }
            else -> apps.filter { it.key !in hiddenKeys }
        }
        base.sortedWith(
            compareBy<AppEntry>({ bucketOf(it.label) == '#' }, { it.label.lowercase() })
        )
    }

    val drawerLetters: List<Char> by derivedStateOf {
        drawerApps.map { bucketOf(it.label) }.distinct()
    }

    /** Search screen ke "Recently installed" ke liye. */
    val recentApps: List<AppEntry> by derivedStateOf {
        apps
            .filter { it.key !in hiddenKeys && it.installTime > 0L }
            .sortedByDescending { it.installTime }
            .take(4)
    }

    val musicApps: List<AppEntry> by derivedStateOf {
        val byPackage = apps.groupBy { it.packageName }
        MUSIC_PACKAGES.mapNotNull { byPackage[it]?.firstOrNull() }.take(3)
    }

    private val refreshLock = Mutex()

    /** App list dobara padho. Ek saath kai refresh aayein to ek ke baad ek chalte hain (purana natija naye ko overwrite nahi karta). */
    suspend fun refresh() {
        refreshLock.withLock {
            apps = withContext(Dispatchers.Default) { loadApps() }
        }
    }

    fun refreshPermissions() {
        notifAccess = NotifActions.hasAccess(appContext)
        usageAccess = Usage.hasAccess(appContext)
        extras.refresh()
    }

    // ---- navigation ----

    fun openDrawer() {
        foldersOpen = false
        settingsOpen = false
        if (homeOnly) {
            // Drawer nahi hai: apps wale home page par jao (rail scrub apna page khud chunta hai).
            if (scrubLetter == null) appsTick++
            return
        }
        drawerOpen = true
    }

    fun openFolders() {
        foldersOpen = true
    }

    fun openSearch() {
        query = ""
        searchOpen = true
    }

    fun openSettings() {
        settingsPage = null
        settingsOpen = true
    }

    fun closeSettings() {
        settingsPage = null
        settingsOpen = false
    }

    /** Settings se: "Recently installed" (search screen) kholo. */
    fun showRecent() {
        settingsOpen = false
        query = ""
        searchOpen = true
    }

    /** Settings se: drawer mein sirf hidden apps dikhao. */
    fun showHiddenApps() {
        if (extras.hiddenLock) {
            withAuth("Hidden apps") { openHiddenView() }
        } else {
            openHiddenView()
        }
    }

    private fun openHiddenView() {
        searchOpen = false
        foldersOpen = false
        settingsOpen = false
        hiddenView = true
        drawerOpen = true
    }

    fun closeAll() {
        homeTick++
        clockMoveMode = false
        homeMoveMode = false
        widgets.moveMode = false
        drawerOpen = false
        foldersOpen = false
        settingsOpen = false
        settingsPage = null
        hiddenView = false
        searchOpen = false
        scrubLetter = null
        railTouchY = -1f
        query = ""
        sheetApp = null
        breakerApp = null
    }

    /** Back button: sabse upar wali cheez band karo. */
    fun back() {
        when {
            clockMoveMode -> endClockMove()
            homeMoveMode -> endHomeMove()
            widgets.moveMode -> endWidgetMove()
            sheetApp != null -> sheetApp = null
            breakerApp != null -> breakerApp = null
            settingsOpen -> if (settingsPage != null) settingsPage = null else settingsOpen = false
            foldersOpen -> foldersOpen = false
            searchOpen -> {
                searchOpen = false
                query = ""
            }
            hiddenView -> hiddenView = false
            else -> closeAll()
        }
    }

    // ---- launching (+ usage breaker) ----

    fun requestLaunch(app: AppEntry) {
        val limit = extras.limitFor(app.packageName, usageLimitMin)
        if (limit > 0 && usageAccess) {
            val used = Usage.minutesToday(appContext, app.packageName)
            if (used >= limit) {
                breakerMinutes = used
                breakerApp = app
                return
            }
        }
        openApp(app)
    }

    fun openApp(app: AppEntry) {
        breakerApp = null
        extras.recordLaunch(app.key)
        Zen.pushRecent(app.key)
        Actions.launch(appContext, app)
        closeAll()
    }

    // ---- pinned / hidden ----

    /** true = kaam ho gaya, false = home pe limit poori ho chuki hai. */
    fun togglePin(app: AppEntry): Boolean {
        val current = pinnedKeys
        if (app.key in current) {
            savePinned(current - app.key)
            return true
        }
        if (current.size >= homeLimit) return false
        savePinned(current + app.key)
        return true
    }

    fun toggleHidden(app: AppEntry) {
        val next = if (app.key in hiddenKeys) hiddenKeys - app.key else hiddenKeys + app.key
        hiddenKeys = next
        prefs.edit().putStringSet(KEY_HIDDEN, next).apply()
        if (app.key in next && app.key in pinnedKeys) {
            savePinned(pinnedKeys - app.key)
        }
    }

    // ---- folders ----

    fun createFolder(name: String): Boolean {
        val clean = name.trim().take(24)
        if (clean.isEmpty() || folders.size >= MAX_FOLDERS) return false
        saveFolders(folders + Folder(System.currentTimeMillis().toString(), clean, emptyList()))
        return true
    }

    fun deleteFolder(id: String) {
        saveFolders(folders.filterNot { it.id == id })
    }

    fun toggleInFolder(folderId: String, app: AppEntry) {
        saveFolders(
            folders.map { folder ->
                when {
                    folder.id != folderId -> folder
                    app.key in folder.keys -> folder.copy(keys = folder.keys - app.key)
                    else -> folder.copy(keys = folder.keys + app.key)
                }
            }
        )
    }

    fun folderApps(folder: Folder): List<AppEntry> {
        val byKey = apps.associateBy { it.key }
        return folder.keys.mapNotNull { byKey[it] }.filter { it.key !in hiddenKeys }
    }

    // ---- settings setters ----

    fun chooseTheme(index: Int) {
        themeIndex = index.coerceIn(0, Themes.lastIndex)
        prefs.edit().putInt(KEY_THEME, themeIndex).apply()
    }

    fun updateShowDots(value: Boolean) {
        showDots = value
        prefs.edit().putBoolean(KEY_DOTS, value).apply()
    }

    fun updatePlugAndPlay(value: Boolean) {
        plugAndPlay = value
        prefs.edit().putBoolean(KEY_PNP, value).apply()
    }

    fun updateUsageLimit(minutes: Int) {
        usageLimitMin = minutes
        prefs.edit().putInt(KEY_LIMIT, minutes).apply()
    }

    fun updateFocusMode(value: Boolean) {
        focusManual = value
        prefs.edit().putBoolean(KEY_FOCUS, value).apply()
        // Schedule ki window mein haath se band karo to aaj ke liye schedule ruk jaata hai.
        if (value) extras.clearPause() else extras.pauseToday()
    }

    fun updateDim(level: Int) {
        dimLevel = level.coerceIn(0, 2)
        prefs.edit().putInt(KEY_DIM, dimLevel).apply()
    }

    fun updateSwipeDown(search: Boolean) {
        swipeDownSearch = search
        prefs.edit().putBoolean(KEY_SWIPE, search).apply()
    }

    fun updateHomeStyle(style: Int) {
        homeStyle = style.coerceIn(0, 2)
        prefs.edit().putInt(KEY_HOME_STYLE, homeStyle).apply()
    }

    fun updateHomeAlign(align: Int) {
        homeAlign = align.coerceIn(0, 1)
        prefs.edit().putInt(KEY_HOME_ALIGN, homeAlign).apply()
    }

    fun updateClockStyle(style: Int) {
        clockStyle = style.coerceIn(0, CLOCK_COUNT - 1)
        prefs.edit().putInt(KEY_CLOCK, clockStyle).apply()
    }

    fun updateIconLook(look: Int) {
        iconLook = look.coerceIn(0, LOOK_COUNT - 1)
        prefs.edit().putInt(KEY_LOOK, iconLook).putInt("drawer_look", drawerLook).apply()
    }

    fun updateIconScale(value: Float) {
        iconScale = value.coerceIn(ICON_SCALE_MIN, ICON_SCALE_MAX)
        prefs.edit().putFloat(KEY_ICON_SCALE, iconScale).apply()
    }

    fun updateTextScale(value: Float) {
        textScale = value.coerceIn(TEXT_SCALE_MIN, TEXT_SCALE_MAX)
        prefs.edit().putFloat(KEY_TEXT_SCALE, textScale).apply()
    }

    fun updateDrawerIconScale(value: Float) {
        drawerIconScale = value.coerceIn(ICON_SCALE_MIN, ICON_SCALE_MAX)
        prefs.edit().putFloat(KEY_DRAWER_ICON_SCALE, drawerIconScale).apply()
    }

    fun updateDrawerTextScale(value: Float) {
        drawerTextScale = value.coerceIn(TEXT_SCALE_MIN, TEXT_SCALE_MAX)
        prefs.edit().putFloat(KEY_DRAWER_TEXT_SCALE, drawerTextScale).apply()
    }

    fun resetSizes() {
        updateIconScale(1f)
        updateTextScale(1f)
        updateDrawerIconScale(1f)
        updateDrawerTextScale(1f)
    }

    // ---- folder tiles ----

    /** Home par tile bankar dikhne wale folders (khali folder chhod kar), pehle tileCount. */
    fun tileFolders(): List<Pair<Folder, List<AppEntry>>> =
        folders.map { it to folderApps(it) }.filter { it.second.isNotEmpty() }.take(tileCount)

    fun updateTilesOn(value: Boolean) {
        tilesOn = value
        prefs.edit().putBoolean(KEY_TILES_ON, value).apply()
    }

    fun updateTileShape(value: Int) {
        tileShape = value.coerceIn(0, TILE_SHAPE_COUNT - 1)
        prefs.edit().putInt(KEY_TILE_SHAPE, tileShape).apply()
    }

    fun updateTileScale(value: Float) {
        tileScale = value.coerceIn(TILE_SCALE_MIN, TILE_SCALE_MAX)
        prefs.edit().putFloat(KEY_TILE_SCALE, tileScale).apply()
    }

    fun updateTileGlass(value: Int) {
        tileGlass = value.coerceIn(0, 3)
        prefs.edit().putInt(KEY_TILE_GLASS, tileGlass).apply()
    }

    fun updateTileBorder(value: Boolean) {
        tileBorder = value
        prefs.edit().putBoolean(KEY_TILE_BORDER, value).apply()
    }

    fun updateTileTitle(value: Boolean) {
        tileTitle = value
        prefs.edit().putBoolean(KEY_TILE_TITLE, value).apply()
    }

    fun updateTileNames(value: Boolean) {
        tileNames = value
        prefs.edit().putBoolean(KEY_TILE_NAMES, value).apply()
    }

    fun updateTileCount(value: Int) {
        tileCount = value.coerceIn(1, 3)
        prefs.edit().putInt(KEY_TILE_COUNT, tileCount).apply()
    }

    fun updateTileCols(value: Int) {
        tileCols = value.coerceIn(3, 5)
        prefs.edit().putInt(KEY_TILE_COLS, tileCols).apply()
    }

    fun updateTileTop(value: Boolean) {
        tileTop = value
        prefs.edit().putBoolean(KEY_TILE_TOP, value).apply()
    }

    /** Tile ka style (shape, size, glass, border, title, names, apps per tile, position) wapas default; on/off aur tiles ki ginti nahi badalti. */
    fun resetTiles() {
        updateTileShape(TILE_PILL)
        updateTileScale(1f)
        updateTileGlass(1)
        updateTileBorder(true)
        updateTileTitle(true)
        updateTileNames(true)
        updateTileCols(3)
        updateTileTop(false)
    }

    fun updateRailHome(value: Boolean) {
        railHome = value
        prefs.edit().putBoolean(KEY_RAIL_HOME, value).apply()
    }

    fun updateRailDrawer(value: Boolean) {
        railDrawer = value
        prefs.edit().putBoolean(KEY_RAIL_DRAWER, value).apply()
    }

    // ---- clock ko khiskana ----

    /** Clock ki jagah badli hui hai (default nahi). */
    val clockCustom: Boolean
        get() = clockX >= 0f && clockY >= 0f

    /** Settings band karke home par clock move mode shuru karo. */
    fun startClockMove() {
        searchOpen = false
        foldersOpen = false
        settingsOpen = false
        settingsPage = null
        drawerOpen = false
        hiddenView = false
        sheetApp = null
        scrubLetter = null
        railTouchY = -1f
        homeMoveMode = false
        widgets.moveMode = false
        clockMoveMode = true
    }

    /** Drag ke dauran jagah badlo (abhi save nahi hota). */
    fun moveClock(xDp: Float, yDp: Float) {
        clockX = xDp
        clockY = yDp
    }

    /** Ungli uthne par jagah save. */
    fun saveClock() {
        prefs.edit().putFloat(KEY_CLOCK_X, clockX).putFloat(KEY_CLOCK_Y, clockY).apply()
    }

    fun endClockMove() {
        saveClock()
        clockMoveMode = false
    }

    /** Clock ko wapas default jagah (top-left). */
    fun resetClock() {
        clockX = -1f
        clockY = -1f
        saveClock()
        clockMoveMode = false
    }

    // ---- widgets ko khiskana ----

    /** Settings band karke home par widgets ka move mode shuru karo (koi widget on na ho to kuch nahi hota). */
    fun startWidgetMove() {
        if (widgets.activeCount == 0) return
        searchOpen = false
        foldersOpen = false
        settingsOpen = false
        settingsPage = null
        drawerOpen = false
        hiddenView = false
        sheetApp = null
        scrubLetter = null
        railTouchY = -1f
        clockMoveMode = false
        homeMoveMode = false
        widgets.moveMode = true
    }

    fun endWidgetMove() {
        widgets.savePositions()
        widgets.moveMode = false
    }

    /** Sab widgets wapas default jagah. */
    fun resetWidgetPositions() {
        widgets.resetPositions()
        widgets.moveMode = false
    }

    /** Home ke widget se seedha uski settings kholo. */
    fun openWidgetSettings(id: String) {
        settingsPage = "widget:$id"
        settingsOpen = true
    }

    // ---- home ke apps ko khiskana ----

    /** Kam se kam ek pinned app ki jagah badli hui hai. */
    val hasAppPos: Boolean
        get() = homePinned.any { it.key in appPos }

    /** Home par apps ka move mode shuru karo (pinned apps na hon to kuch nahi hota). */
    fun startHomeMove() {
        if (pinnedApps.isEmpty()) return
        searchOpen = false
        foldersOpen = false
        settingsOpen = false
        settingsPage = null
        drawerOpen = false
        hiddenView = false
        sheetApp = null
        scrubLetter = null
        railTouchY = -1f
        clockMoveMode = false
        widgets.moveMode = false
        homeMoveMode = true
    }

    /** Move mode shuru hote hi sab pinned apps ko unki abhi ki jagah par tairne do (jinki jagah pehle se nahi thi). */
    fun seedAppPos(seed: Map<String, Pair<Float, Float>>) {
        if (seed.isEmpty()) return
        val next = LinkedHashMap(appPos)
        seed.forEach { (key, pos) -> if (key !in next) next[key] = pos }
        appPos = next
        saveAppPos()
    }

    /** Drag ke dauran ek app ki jagah badlo (ungli uthne par save). */
    fun moveApp(key: String, xDp: Float, yDp: Float) {
        val next = LinkedHashMap(appPos)
        next[key] = xDp to yDp
        appPos = next
    }

    fun saveAppPos() {
        val text = appPos.entries.joinToString("\n") { "${it.key}\t${it.value.first}\t${it.value.second}" }
        prefs.edit().putString(KEY_APP_POS, text).apply()
    }

    fun endHomeMove() {
        saveAppPos()
        homeMoveMode = false
    }

    /** Sab apps wapas default list mein. */
    fun resetAppPos() {
        appPos = emptyMap()
        saveAppPos()
        homeMoveMode = false
    }

    private fun readAppPos(): Map<String, Pair<Float, Float>> {
        val out = LinkedHashMap<String, Pair<Float, Float>>()
        prefs.getString(KEY_APP_POS, "").orEmpty().split("\n").forEach { line ->
            val parts = line.split("\t")
            if (parts.size == 3) {
                val x = parts[1].toFloatOrNull()
                val y = parts[2].toFloatOrNull()
                if (x != null && y != null) out[parts[0]] = x to y
            }
        }
        return out
    }

    fun updateFont(index: Int) {
        fontIndex = index.coerceIn(0, MistFonts.lastIndex)
        prefs.edit().putInt(KEY_FONT, fontIndex).apply()
    }

    /** Chune hue look (Monochrome / Duotone / Dark tile / Grey tile / 3D Clay / Gradient / Dark glass) ke icons background mein banao; ek baar bane to cache rehte hain. */
    suspend fun ensureStyled() {
        val looks = setOf(iconLook, drawerLook)
        // Pack icons bade bitmap hain: jo pack kahin use nahi ho raha uske bitmaps hata do.
        val keep = styledIcons.filterKeys { k ->
            val l = k.substringBefore(':').toIntOrNull() ?: -1
            l < LOOK_CLAY || l in looks
        }
        if (keep.size != styledIcons.size) styledIcons = keep
        looks.forEach { buildLook(it) }
    }

    private suspend fun buildLook(look: Int) {
        val needsBitmaps = look == LOOK_MONO || look == LOOK_TINT || look == LOOK_TILE ||
            look == LOOK_SLATE || look >= LOOK_CLAY
        if (!needsBitmaps) return
        val missing = apps.filter { "$look:${it.key}" !in styledIcons }
        if (missing.isEmpty()) return
        val built = withContext(Dispatchers.Default) {
            val map = HashMap<String, ImageBitmap>()
            missing.forEach { app ->
                val bmp = IconStyler.build(appContext, app.packageName, app.activityName, look, app.label)
                if (bmp != null) map["$look:${app.key}"] = bmp.asImageBitmap()
            }
            map
        }
        styledIcons = styledIcons + built
    }

    fun updateTextSize(level: Int) {
        textSizeLevel = level.coerceIn(0, 2)
        prefs.edit().putInt(KEY_TEXT, textSizeLevel).apply()
    }

    // ---- storage ----

    private fun loadApps(): List<AppEntry> {
        val pm = appContext.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != appContext.packageName }
            .map { info ->
                AppEntry(
                    label = info.loadLabel(pm).toString(),
                    packageName = info.activityInfo.packageName,
                    activityName = info.activityInfo.name,
                    icon = runCatching { info.loadIcon(pm).toBitmap(128, 128).asImageBitmap() }.getOrNull(),
                    installTime = runCatching {
                        pm.getPackageInfo(info.activityInfo.packageName, 0).firstInstallTime
                    }.getOrDefault(0L)
                )
            }
            .plus(WebLinks.entries(appContext))
            .sortedBy { it.label.lowercase() }
    }

    private fun savePinned(list: List<String>) {
        pinnedKeys = list
        prefs.edit().putString(KEY_PINNED, list.joinToString("\n")).apply()
    }

    private fun saveFolders(list: List<Folder>) {
        folders = list
        val array = JSONArray()
        list.forEach { folder ->
            array.put(
                JSONObject()
                    .put("id", folder.id)
                    .put("name", folder.name)
                    .put("keys", JSONArray(folder.keys))
            )
        }
        prefs.edit().putString(KEY_FOLDERS, array.toString()).apply()
    }

    private fun readPinned(): List<String> =
        prefs.getString(KEY_PINNED, "").orEmpty().split("\n").filter { it.isNotBlank() }

    private fun readHidden(): Set<String> =
        prefs.getStringSet(KEY_HIDDEN, emptySet()).orEmpty().toSet()

    private fun readFolders(): List<Folder> = runCatching {
        val array = JSONArray(prefs.getString(KEY_FOLDERS, "[]"))
        List(array.length()) { i ->
            val obj = array.getJSONObject(i)
            val keys = obj.getJSONArray("keys")
            Folder(
                id = obj.getString("id"),
                name = obj.getString("name"),
                keys = List(keys.length()) { k -> keys.getString(k) }
            )
        }
    }.getOrDefault(emptyList())

    companion object {
        const val ICON_SCALE_MIN = 0.6f
        const val ICON_SCALE_MAX = 1.6f
        const val TEXT_SCALE_MIN = 0.7f
        const val TEXT_SCALE_MAX = 1.5f

        const val TILE_PILL = 0
        const val TILE_ROUNDED = 1
        const val TILE_ANGLED = 2
        const val TILE_SQUARE = 3
        const val TILE_SHAPE_COUNT = 4
        const val TILE_SCALE_MIN = 0.7f
        const val TILE_SCALE_MAX = 1.6f

        const val MAX_PINNED = 8
        const val MAX_ICON_PINNED = 8
        const val MAX_FOLDERS = 6

        const val HOME_NAMES = 0
        const val HOME_ICON_SIDE = 1
        const val HOME_ICON_ABOVE = 2

        const val CLOCK_MINIMAL = 0
        const val CLOCK_STACKED = 1
        const val CLOCK_CLASSIC = 2
        const val CLOCK_TYPO = 3   // Stacked Typography
        const val CLOCK_RING = 4   // Geometric Ring
        const val CLOCK_CARD = 5   // Split-Card Gradient
        const val CLOCK_COUNT = 6

        const val HOME_ALIGN_CENTER = 0
        const val HOME_ALIGN_LEFT = 1

        private const val KEY_PINNED = "pinned"
        private const val KEY_HIDDEN = "hidden"
        private const val KEY_FOLDERS = "folders"
        private const val KEY_THEME = "theme"
        private const val KEY_DOTS = "dots"
        private const val KEY_PNP = "plug_and_play"
        private const val KEY_LIMIT = "usage_limit"
        private const val KEY_FOCUS = "focus_mode"
        private const val KEY_DIM = "dim_level"
        private const val KEY_TEXT = "text_size"
        private const val KEY_SWIPE = "swipe_down_search"
        private const val KEY_HOME_STYLE = "home_style"
        private const val KEY_HOME_ALIGN = "home_align"
        private const val KEY_CLOCK = "clock_style"
        private const val KEY_LOOK = "icon_look"
        private const val KEY_FONT = "font_index"
        private const val KEY_RAIL_HOME = "rail_home"
        private const val KEY_RAIL_DRAWER = "rail_drawer"
        private const val KEY_CLOCK_X = "clock_x"
        private const val KEY_CLOCK_Y = "clock_y"
        private const val KEY_APP_POS = "app_pos"
        private const val KEY_ICON_SCALE = "icon_scale"
        private const val KEY_TEXT_SCALE = "text_scale"
        private const val KEY_DRAWER_ICON_SCALE = "drawer_icon_scale"
        private const val KEY_DRAWER_TEXT_SCALE = "drawer_text_scale"
        private const val KEY_TILES_ON = "tiles_on"
        private const val KEY_TILE_SHAPE = "tile_shape"
        private const val KEY_TILE_SCALE = "tile_scale"
        private const val KEY_TILE_GLASS = "tile_glass"
        private const val KEY_TILE_BORDER = "tile_border"
        private const val KEY_TILE_TITLE = "tile_title"
        private const val KEY_TILE_NAMES = "tile_names"
        private const val KEY_TILE_COUNT = "tile_count"
        private const val KEY_TILE_COLS = "tile_cols"
        private const val KEY_TILE_TOP = "tile_top"

        val MUSIC_PACKAGES = listOf(
            "com.spotify.music",
            "com.google.android.apps.youtube.music",
            "com.jio.media.jiobeats",
            "com.gaana",
            "com.bsbportal.music",
            "com.apple.android.music",
            "com.amazon.mp3",
            "deezer.android.app",
            "com.soundcloud.android",
            "com.sec.android.app.music",
            "com.google.android.youtube"
        )
    }
}
