package com.mist.launcher

import android.content.Context
import android.content.Intent
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicTextField
import android.net.Uri
import android.content.pm.PackageManager
import android.content.SharedPreferences
import android.os.PowerManager
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.MediaStore
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

/**
 * Infographic wale features ka shared state aur logic (sab kuch yahin, purani files mein sirf chhote jode gaye hain):
 *  - Zen mode: timer wala focus. Baaki apps chhup jaate hain aur unki notifications tab tak rok di jaati hain.
 *  - OLED: battery saver on hone par pure black theme.
 *  - Blind gestures: khaali jagah par double tap / do ungli swipe / long press ko koi bhi kaam do.
 *  - Compact folders + label size (Normal / XS / Hidden).
 *  - Recent apps (search ke quick row ke liye).
 */
object Zen {

    private const val PREFS = "mist_zen"
    private const val K_UNTIL = "until"
    private const val K_MIN = "min"
    private const val K_ALLOW = "allow"
    private const val K_OLED_AUTO = "oled_auto"
    private const val K_COMPACT = "compact"
    private const val K_LABEL = "label"
    private const val K_G_DOUBLE = "g_double"
    private const val K_G_DOWN = "g_two_down"
    private const val K_G_UP = "g_two_up"
    private const val K_G_LONG = "g_long"
    private const val K_RECENT = "recent"
    private const val K_WIDGET_BARE = "widget_bare"
    private const val K_ROW_RECENT = "row_recent"
    private const val K_ROW_QUICK = "row_quick"

    private var prefs: SharedPreferences? = null
    private var appCtx: Context? = null
    private var allow: Set<String> = emptySet()
    private var multiAt = 0L

    /** Zen session kab khatam hogi (ms). 0 = chal nahi rahi. */
    var until by mutableLongStateOf(0L)
        private set
    var nowMs by mutableLongStateOf(System.currentTimeMillis())
        private set
    var sessionMin by mutableIntStateOf(25)
        private set
    var oledAuto by mutableStateOf(false)
        private set
    var batterySaver by mutableStateOf(false)
        private set
    var compactFolders by mutableStateOf(false)
        private set

    /** 0 = Normal, 1 = XS, 2 = Hidden. */
    var labelMode by mutableIntStateOf(0)
        private set
    var gestDouble by mutableStateOf("default")
        private set
    var gestTwoDown by mutableStateOf("none")
        private set
    var gestTwoUp by mutableStateOf("none")
        private set
    var gestLong by mutableStateOf("default")
        private set
    var recent by mutableStateOf<List<String>>(emptyList())
        private set

    /** true = widgets ka box (background / border) nahi dikhta, sirf unka text / chitra. */
    var widgetBare by mutableStateOf(true)
        private set

    /** Search screen ki "Recent apps" row on/off. */
    var recentRow by mutableStateOf(true)
        private set

    /** Search screen ki "Quick actions" row on/off. */
    var quickRow by mutableStateOf(true)
        private set

    val active: Boolean
        get() = until > nowMs

    val minutesLeft: Int
        get() = (((until - nowMs) + 59_999L) / 60_000L).toInt().coerceAtLeast(0)

    /** Naya session / theme ke liye: OLED abhi lagana hai ya nahi. */
    val oledNow: Boolean
        get() = oledAuto && batterySaver

    fun init(context: Context) {
        if (prefs != null) return
        val app = context.applicationContext
        appCtx = app
        val p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        until = p.getLong(K_UNTIL, 0L)
        sessionMin = p.getInt(K_MIN, 25).coerceIn(5, 180)
        allow = p.getStringSet(K_ALLOW, emptySet()) ?: emptySet()
        oledAuto = p.getBoolean(K_OLED_AUTO, false)
        compactFolders = p.getBoolean(K_COMPACT, false)
        labelMode = p.getInt(K_LABEL, 0).coerceIn(0, 2)
        gestDouble = p.getString(K_G_DOUBLE, "default") ?: "default"
        gestTwoDown = p.getString(K_G_DOWN, "none") ?: "none"
        gestTwoUp = p.getString(K_G_UP, "none") ?: "none"
        gestLong = p.getString(K_G_LONG, "default") ?: "default"
        siteOn = p.getBoolean("site_on", false)
        siteUrl = p.getString("site_url", "") ?: ""
        siteBrowser = p.getString("site_browser", "") ?: ""
        recent = (p.getString(K_RECENT, "") ?: "").split("|").filter { it.isNotEmpty() }
        widgetBare = p.getBoolean(K_WIDGET_BARE, true)
        recentRow = p.getBoolean(K_ROW_RECENT, true)
        quickRow = p.getBoolean(K_ROW_QUICK, true)
        tick()
    }

    /** LauncherRoot har kuch second mein bulata hai. */
    fun tick() {
        nowMs = System.currentTimeMillis()
        if (until != 0L && until <= nowMs) {
            until = 0L
            prefs?.edit()?.putLong(K_UNTIL, 0L)?.apply()
        }
        val ctx = appCtx
        if (ctx != null) {
            batterySaver = runCatching {
                (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isPowerSaveMode
            }.getOrDefault(false)
        }
    }

    // ---------------------------------------------------------------- Zen session

    fun start(state: LauncherState, minutes: Int = sessionMin) {
        val p = prefs ?: return
        val min = minutes.coerceIn(5, 180)
        val packages = HashSet<String>()
        state.homePinned.forEach { packages.add(it.packageName) }
        state.folders.forEach { folder ->
            state.folderApps(folder).forEach { packages.add(it.packageName) }
        }
        allow = packages
        sessionMin = min
        nowMs = System.currentTimeMillis()
        until = nowMs + min * 60_000L
        p.edit()
            .putLong(K_UNTIL, until)
            .putInt(K_MIN, min)
            .putStringSet(K_ALLOW, packages)
            .apply()
        MistNotificationService.instance?.let { holdAll(it) }
    }

    fun stop() {
        until = 0L
        prefs?.edit()?.putLong(K_UNTIL, 0L)?.apply()
    }

    fun setSession(minutes: Int) {
        sessionMin = minutes.coerceIn(5, 180)
        prefs?.edit()?.putInt(K_MIN, sessionMin)?.apply()
    }

    private fun essential(pkg: String): Boolean {
        if (pkg in allow) return true
        val p = pkg.lowercase()
        return p.contains("dialer") || p.contains("telecom") || p.contains("incallui") ||
            p.contains("deskclock") || p.contains("alarm") || p == "android" ||
            p.startsWith("com.android.phone") || p.startsWith("com.android.systemui")
    }

    /** Zen chal rahi ho to non-essential notification ko session khatam hone tak rok do (snooze). */
    fun holdIfNeeded(service: NotificationListenerService, sbn: StatusBarNotification) {
        val now = System.currentTimeMillis()
        if (until <= now) return
        if (sbn.isOngoing || sbn.packageName == service.packageName || essential(sbn.packageName)) return
        runCatching { service.snoozeNotification(sbn.key, until - now) }
    }

    fun holdAll(service: NotificationListenerService) {
        val list = runCatching { service.activeNotifications }.getOrNull() ?: return
        list.forEach { holdIfNeeded(service, it) }
    }

    // ---------------------------------------------------------------- OLED / folders / labels

    fun updateOledAuto(v: Boolean) {
        oledAuto = v
        prefs?.edit()?.putBoolean(K_OLED_AUTO, v)?.apply()
    }

    fun updateCompact(v: Boolean) {
        compactFolders = v
        prefs?.edit()?.putBoolean(K_COMPACT, v)?.apply()
    }

    fun updateLabelMode(v: Int) {
        labelMode = v.coerceIn(0, 2)
        prefs?.edit()?.putInt(K_LABEL, labelMode)?.apply()
    }

    fun labelScale(): Float = if (labelMode == 1) 0.74f else 1f

    fun updateWidgetBare(v: Boolean) {
        widgetBare = v
        prefs?.edit()?.putBoolean(K_WIDGET_BARE, v)?.apply()
    }

    fun updateRecentRow(v: Boolean) {
        recentRow = v
        prefs?.edit()?.putBoolean(K_ROW_RECENT, v)?.apply()
    }

    fun updateQuickRow(v: Boolean) {
        quickRow = v
        prefs?.edit()?.putBoolean(K_ROW_QUICK, v)?.apply()
    }

    // ---------------------------------------------------------------- recent apps

    fun pushRecent(key: String) {
        recent = (listOf(key) + recent.filter { it != key }).take(8)
        prefs?.edit()?.putString(K_RECENT, recent.joinToString("|"))?.apply()
    }

    // ---------------------------------------------------------------- blind gestures

    class Choice(val id: String, val label: String)

    fun choices(withDefault: Boolean): List<Choice> {
        val list = ArrayList<Choice>()
        if (withDefault) list.add(Choice("default", "Default"))
        list.add(Choice("none", "None"))
        list.add(Choice("lock", "Lock"))
        list.add(Choice("camera", "Camera"))
        list.add(Choice("settings", "Settings"))
        list.add(Choice("search", "Search"))
        list.add(Choice("notif", "Notifications"))
        list.add(Choice("zen", "Zen"))
        list.add(Choice("drawer", "All apps"))
        list.add(Choice("app", "App..."))
        return list
    }

    fun setGesture(slot: Int, id: String) {
        val p = prefs ?: return
        when (slot) {
            0 -> {
                gestDouble = id
                p.edit().putString(K_G_DOUBLE, id).apply()
            }
            1 -> {
                gestTwoDown = id
                p.edit().putString(K_G_DOWN, id).apply()
            }
            2 -> {
                gestTwoUp = id
                p.edit().putString(K_G_UP, id).apply()
            }
            else -> {
                gestLong = id
                p.edit().putString(K_G_LONG, id).apply()
            }
        }
    }

    // ---- hold par website (default OFF; OFF ho to purana long-press) ----
    var siteOn by mutableStateOf(false)
        private set
    var siteUrl by mutableStateOf("")
        private set
    var siteBrowser by mutableStateOf("")
        private set
    val siteActive: Boolean get() = siteOn && siteUrl.isNotBlank()
    /** Long-press ab settings ke alawa kuchh aur karta hai. */
    val holdTaken: Boolean get() = siteActive || gestLong != "default"

    fun updateSite(on: Boolean, url: String, browser: String) {
        siteOn = on
        siteUrl = url
        siteBrowser = browser
        prefs?.edit()?.putBoolean("site_on", on)?.putString("site_url", url)?.putString("site_browser", browser)?.apply()
    }

    fun longPress(state: LauncherState, context: Context, onLaunch: (AppEntry) -> Unit): Boolean {
        if (!siteActive) return gesture(gestLong, state, context, onLaunch)
        val raw = siteUrl.trim()
        val url = if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) raw else "https://$raw"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (siteBrowser.isNotEmpty()) intent.setPackage(siteBrowser)
        // Chuna hua browser na mile to default se kholo.
        runCatching { context.startActivity(intent) }.onFailure {
            runCatching { context.startActivity(intent.setPackage(null)) }
                .onFailure { Toast.makeText(context, "Website nahi khul saki", Toast.LENGTH_SHORT).show() }
        }
        return true
    }

    fun markMulti() {
        multiAt = SystemClock.uptimeMillis()
    }

    /** Abhi abhi do ungli wala touch tha: tab ek-ungli wale swipe ko ignore karo. */
    fun multiRecent(): Boolean = SystemClock.uptimeMillis() - multiAt < 600L

    /** true = is gesture ka kaam yahin ho gaya (ya "None"); false = "Default" (purana behaviour chalao). */
    fun gesture(id: String, state: LauncherState, context: Context, onLaunch: (AppEntry) -> Unit): Boolean {
        if (id == "default") return false
        when {
            id == "none" -> {
            }
            id == "lock" -> {
                if (!state.extras.lockNow()) {
                    Toast.makeText(context, "Turn on 'Double-tap to lock' in Settings > Gestures first", Toast.LENGTH_LONG).show()
                }
            }
            id == "camera" -> startSafe(context, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            id == "settings" -> startSafe(context, Intent(android.provider.Settings.ACTION_SETTINGS))
            id == "search" -> state.openSearch()
            id == "notif" -> Actions.expandNotifications(context)
            id == "zen" -> toggle(state)
            id == "drawer" -> state.openDrawer()
            id.startsWith("app:") -> {
                val pkg = id.removePrefix("app:")
                val app = state.apps.firstOrNull { it.packageName == pkg }
                if (app != null) onLaunch(app)
            }
        }
        return true
    }

    fun toggle(state: LauncherState) {
        if (active) stop() else start(state)
    }

    fun startSafe(context: Context, intent: Intent) {
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun gestureLabel(id: String, state: LauncherState): String {
        if (id.startsWith("app:")) {
            val pkg = id.removePrefix("app:")
            return "App: " + (state.apps.firstOrNull { it.packageName == pkg }?.label ?: pkg)
        }
        return choices(true).firstOrNull { it.id == id }?.label ?: id
    }
}

// ---------------------------------------------------------------- do ungli swipe

/** Do (ya zyada) ungli se upar / neeche swipe. Touch ko consume nahi karta, sirf dekhta hai. */
fun Modifier.twoFingerSwipe(onSwipe: (up: Boolean) -> Unit): Modifier = pointerInput(Unit) {
    val threshold = 64.dp.toPx()
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var fired = false
        var startY = -1f
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val down = event.changes.filter { it.pressed }
            if (down.isEmpty()) break
            if (down.size >= 2) {
                Zen.markMulti()
                val avg = down.map { it.position.y }.average().toFloat()
                if (startY < 0f) startY = avg
                val dy = avg - startY
                if (!fired && abs(dy) > threshold) {
                    fired = true
                    onSwipe(dy < 0f)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- home pe Zen banner

@Composable
fun ZenBanner(state: LauncherState) {
    val theme = LocalTheme.current
    Column(Modifier.padding(bottom = 18.dp)) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(theme.field)
                .padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(theme.accent)
            )
            Spacer(Modifier.width(8.dp))
            MistText(
                text = "Focus Active",
                style = TextStyle(color = theme.dim, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            )
        }
        Spacer(Modifier.height(14.dp))
        MistText(
            text = "Zen Mode · " + Zen.minutesLeft + "m left",
            style = TextStyle(color = theme.text, fontSize = 26.sp, fontWeight = FontWeight.Light, shadow = theme.shadow)
        )
        Spacer(Modifier.height(4.dp))
        Pressable(onClick = { Zen.stop() }) { pressed ->
            MistText(
                text = "End session",
                modifier = Modifier
                    .padding(vertical = 6.dp)
                    .alpha(if (pressed) 0.5f else 1f),
                style = TextStyle(color = theme.faint, fontSize = 14.sp)
            )
        }
    }
}

// ---------------------------------------------------------------- search: recent apps + quick actions

@Composable
fun QuickActionsPanel(state: LauncherState, onLaunch: (AppEntry) -> Unit) {
    val context = LocalContext.current
    val theme = LocalTheme.current
    val recentApps = if (Zen.recentRow) {
        Zen.recent
            .mapNotNull { key -> state.apps.firstOrNull { it.key == key && it.key !in state.hiddenKeys } }
            .take(6)
    } else {
        emptyList()
    }
    if (recentApps.isEmpty() && !Zen.quickRow) return

    Column(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
        if (recentApps.isNotEmpty()) {
            XLabel("RECENT APPS")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                for (app in recentApps) {
                    Pressable(onClick = { onLaunch(app) }) { pressed ->
                        Column(
                            Modifier
                                .width(62.dp)
                                .alpha(if (pressed) 0.5f else 1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            AppIcon(app, 44.dp)
                            Spacer(Modifier.height(6.dp))
                            MistText(
                                text = app.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(color = theme.dim, fontSize = 11.sp)
                            )
                        }
                    }
                }
            }
            if (Zen.quickRow) {
                Spacer(Modifier.height(18.dp))
            }
        }

        if (Zen.quickRow) {
            XLabel("QUICK ACTIONS")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                XPill(if (Zen.active) "End Zen" else "Zen " + Zen.sessionMin + "m") { Zen.toggle(state) }
                XPill("Phone") { Zen.startSafe(context, Intent(Intent.ACTION_DIAL)) }
                XPill("Camera") { Zen.startSafe(context, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) }
                XPill("Timer") { Zen.startSafe(context, Intent(AlarmClock.ACTION_SHOW_TIMERS)) }
                XPill("Settings") { Zen.startSafe(context, Intent(android.provider.Settings.ACTION_SETTINGS)) }
            }
        }
    }
}

@Composable
private fun XLabel(text: String) {
    val theme = LocalTheme.current
    MistText(
        text = text,
        modifier = Modifier.padding(bottom = 10.dp),
        style = TextStyle(color = theme.faint, fontSize = 12.sp, letterSpacing = 1.6.sp, fontWeight = FontWeight.Medium)
    )
}

@Composable
private fun XPill(label: String, onClick: () -> Unit) {
    val theme = LocalTheme.current
    Pressable(onClick = onClick) { pressed ->
        MistText(
            text = label,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(theme.field)
                .padding(horizontal = 18.dp, vertical = 11.dp)
                .alpha(if (pressed) 0.5f else 1f),
            style = TextStyle(color = theme.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        )
    }
}

// ---------------------------------------------------------------- Settings blocks

@Composable
internal fun ZenSessionBlock(state: LauncherState) {
    GroupLabel("ZEN SESSION")
    GroupCard {
        ToggleRow(
            title = "Zen mode",
            subtitle = if (Zen.active) Zen.minutesLeft.toString() + " min left" else "Hide other apps and hold their notifications for a set time",
            checked = Zen.active,
            onChange = { if (it) Zen.start(state) else Zen.stop() }
        ) { tint -> GlyphIcon(Glyph.FOCUS, tint, Modifier.size(20.dp)) }
    }
    val options = listOf(15, 25, 45, 60)
    OptionBlock("LENGTH", "How long one Zen session lasts.") {
        Chips(options.map { "$it min" }, options.indexOf(Zen.sessionMin).coerceAtLeast(0), perRow = 4) {
            Zen.setSession(options[it])
        }
    }
    Footer(
        "Only your home apps and folder apps stay (plus calls and alarms). Notifications from other apps are held " +
            "back and come again when the session ends. Needs Notification access to hold notifications. " +
            "Also on the search screen (Quick actions) and as a gesture."
    )
}

@Composable
internal fun OledBlock(state: LauncherState) {
    GroupLabel("OLED BLACK")
    GroupCard {
        ToggleRow(
            title = "OLED black on Battery Saver",
            subtitle = "Switches to the pure black OLED theme while Battery Saver is on",
            checked = Zen.oledAuto,
            onChange = { Zen.updateOledAuto(it) }
        ) { tint -> GlyphIcon(Glyph.RING, tint, Modifier.size(20.dp)) }
        RowDivider()
        NavRow(
            title = "Monochrome icons",
            subtitle = "One-colour icons on home and in the drawer",
            onClick = {
                state.updateIconLook(LOOK_MONO)
                state.updateDrawerLook(LOOK_MONO)
            }
        ) { tint -> GlyphIcon(Glyph.STAR, tint, Modifier.size(20.dp)) }
    }
    Footer("Pick the 'OLED' theme above any time for true #000000 black.")
}

@Composable
internal fun CompactFoldersBlock() {
    GroupLabel("COMPACT FOLDERS")
    GroupCard {
        ToggleRow(
            title = "Compact folders",
            subtitle = "Tiles shrink to one line; tap to open the apps right there",
            checked = Zen.compactFolders,
            onChange = { Zen.updateCompact(it) }
        ) { tint -> GlyphIcon(Glyph.MORE, tint, Modifier.size(20.dp)) }
    }
    OptionBlock("LABEL SIZE", "Names under icons on home, in folders and in the grid drawer. Hidden keeps icons only.") {
        Chips(listOf("Normal", "XS", "Hidden"), Zen.labelMode, perRow = 3) { Zen.updateLabelMode(it) }
    }
}

@Composable
internal fun GestureActionsBlock(state: LauncherState) {
    GroupLabel("BLIND GESTURES")
    GestureRow(state, 0, "DOUBLE TAP", "Double-tap an empty spot on home.", Zen.gestDouble, true)
    GestureRow(state, 1, "TWO-FINGER SWIPE DOWN", "Swipe down with two fingers.", Zen.gestTwoDown, false)
    GestureRow(state, 2, "TWO-FINGER SWIPE UP", "Swipe up with two fingers.", Zen.gestTwoUp, false)
    GestureRow(state, 3, "LONG PRESS", "Hold an empty spot on home.", Zen.gestLong, true)
    SiteHoldBlock()
    Footer("The screen stays empty: no buttons, just gestures. 'Default' keeps the old behaviour.")
}

@Composable
private fun SiteHoldBlock() {
    val context = LocalContext.current
    val theme = LocalTheme.current
    val browsers = remember {
        val pm = context.packageManager
        val probe = Intent(Intent.ACTION_VIEW, Uri.parse("http://example.com")).addCategory(Intent.CATEGORY_BROWSABLE)
        pm.queryIntentActivities(probe, PackageManager.MATCH_ALL)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .distinctBy { it.first }
    }
    OptionBlock("HOLD PAR WEBSITE", "ON: khaali jagah dabaye rakhne par website khulegi. OFF: upar wala LONG PRESS chalega.") {
        Chips(listOf("ON", "OFF"), if (Zen.siteOn) 0 else 1, perRow = 2) {
            Zen.updateSite(it == 0, Zen.siteUrl, Zen.siteBrowser)
        }
    }
    OptionBlock("WEBSITE ADDRESS", "Jaise instagram.com/accounts/login") {
        BasicTextField(
            value = Zen.siteUrl,
            onValueChange = { Zen.updateSite(Zen.siteOn, it, Zen.siteBrowser) },
            singleLine = true,
            textStyle = TextStyle(color = theme.text, fontSize = 16.sp),
            cursorBrush = SolidColor(theme.text),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
        )
    }
    OptionBlock("BROWSER", "Default mein kuchh links seedha unki app mein khul sakte hain.") {
        val selected = browsers.indexOfFirst { it.first == Zen.siteBrowser } + 1
        Chips(listOf("Default") + browsers.map { it.second }, selected, perRow = 2) {
            Zen.updateSite(Zen.siteOn, Zen.siteUrl, if (it == 0) "" else browsers[it - 1].first)
        }
    }
}

@Composable
private fun GestureRow(state: LauncherState, slot: Int, title: String, hint: String, current: String, withDefault: Boolean) {
    var picking by remember { mutableStateOf(false) }
    val choices = Zen.choices(withDefault)
    val selected = when {
        current.startsWith("app:") -> choices.lastIndex
        else -> choices.indexOfFirst { it.id == current }.coerceAtLeast(0)
    }
    OptionBlock(title + "  ·  " + Zen.gestureLabel(current, state), hint) {
        Chips(choices.map { it.label }, selected, perRow = 3) { index ->
            val choice = choices[index]
            if (choice.id == "app") {
                picking = !picking
            } else {
                picking = false
                Zen.setGesture(slot, choice.id)
            }
        }
        if (picking) {
            val theme = LocalTheme.current
            Spacer(Modifier.height(8.dp))
            state.apps
                .filter { it.key !in state.hiddenKeys }
                .sortedBy { it.label.lowercase() }
                .forEach { app ->
                    Pressable(
                        onClick = {
                            Zen.setGesture(slot, "app:" + app.packageName)
                            picking = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { pressed ->
                        MistText(
                            text = app.label,
                            modifier = Modifier
                                .padding(vertical = 10.dp, horizontal = 4.dp)
                                .alpha(if (pressed) 0.5f else 1f),
                            style = TextStyle(color = theme.text, fontSize = 16.sp)
                        )
                    }
                }
        }
    }
}

// ---------------------------------------------------------------- widgets: sirf text, box nahi

/** Box hatane par widget ka text wallpaper ke upar padhne laayak rahe: theme ke text rang use karo. */
internal fun bareLook(base: WidgetLook, theme: MistTheme): WidgetLook = WidgetLook(
    name = base.name,
    top = Color.Transparent,
    bottom = Color.Transparent,
    border = Color.Transparent,
    accent = base.accent,
    text = theme.text,
    dim = theme.dim,
    track = theme.dim.copy(alpha = 0.28f),
    caps = base.caps,
    radius = base.radius
)

@Composable
internal fun WidgetBoxBlock() {
    GroupLabel("LOOK")
    GroupCard {
        ToggleRow(
            title = "Hide widget box",
            subtitle = "Only the text and numbers show, no card behind them",
            checked = Zen.widgetBare,
            onChange = { Zen.updateWidgetBare(it) }
        ) { tint -> GlyphIcon(Glyph.HIDDEN, tint, Modifier.size(20.dp)) }
    }
    Footer("Turn it off to get the cards back (Neo, Mono, Glass, Light designs).")
}

@Composable
internal fun SearchRowsBlock() {
    GroupLabel("SEARCH SCREEN ROWS")
    GroupCard {
        ToggleRow(
            title = "Recent apps",
            subtitle = "Apps you opened last, shown when search is empty",
            checked = Zen.recentRow,
            onChange = { Zen.updateRecentRow(it) }
        ) { tint -> GlyphIcon(Glyph.RECENT, tint, Modifier.size(20.dp)) }
        RowDivider()
        ToggleRow(
            title = "Quick actions",
            subtitle = "Zen, Phone, Camera, Timer and Settings shortcuts",
            checked = Zen.quickRow,
            onChange = { Zen.updateQuickRow(it) }
        ) { tint -> GlyphIcon(Glyph.MORE, tint, Modifier.size(20.dp)) }
    }
}
