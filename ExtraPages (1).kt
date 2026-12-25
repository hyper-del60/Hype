package com.mist.launcher

import android.Manifest
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

// ---------------------------------------------------------------- search result row

/** Search mein calculator / contact / web wali row (app row jaisa look). */
@Composable
fun QuickRow(
    title: String,
    subtitle: String?,
    onClick: (() -> Unit)? = null,
    actions: List<Pair<String, () -> Unit>> = emptyList()
) {
    Column(Modifier.fillMaxWidth()) {
        if (onClick != null) {
            Pressable(onClick = onClick, modifier = Modifier.fillMaxWidth()) { pressed ->
                QuickText(title, subtitle, pressed)
            }
        } else {
            QuickText(title, subtitle, false)
        }
        if (actions.isNotEmpty()) {
            Row(
                Modifier
                    .padding(horizontal = ListPad)
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                actions.forEach { (label, run) -> QuickPill(label, run) }
            }
        }
    }
}

@Composable
private fun QuickText(title: String, subtitle: String?, pressed: Boolean) {
    val theme = LocalTheme.current
    Column(
        Modifier
            .padding(horizontal = ListPad, vertical = 9.dp)
            .alpha(if (pressed) 0.5f else 1f)
    ) {
        MistText(
            text = title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(color = theme.text, fontSize = 22.sp, fontWeight = FontWeight.Light)
        )
        if (subtitle != null) {
            MistText(
                text = subtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(color = theme.faint, fontSize = 13.sp)
            )
        }
    }
}

@Composable
private fun QuickPill(label: String, onClick: () -> Unit) {
    val theme = LocalTheme.current
    Pressable(onClick = onClick) { pressed ->
        Box(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(theme.text.copy(alpha = 0.10f))
                .padding(horizontal = 14.dp, vertical = 7.dp)
                .alpha(if (pressed) 0.5f else 1f)
        ) {
            MistText(
                text = label,
                style = TextStyle(color = theme.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            )
        }
    }
}

// ---------------------------------------------------------------- Focus page

@Composable
internal fun FocusPage(state: LauncherState) {
    val ex = state.extras
    PageScaffold(title = "Focus", subtitle = "Quiet your app list") {
        GroupLabel("FOCUS MODE")
        GroupCard {
            ToggleRow(
                title = "Focus mode",
                subtitle = "Only pinned and folder apps",
                checked = state.focusMode,
                onChange = { state.updateFocusMode(it) }
            ) { tint -> GlyphIcon(Glyph.FOCUS, tint, Modifier.size(20.dp)) }
        }
        Footer(
            "Drawer shows only your pinned apps and folder apps, and home hides notifications. " +
                "You can also flip it from the Focus button in the drawer."
        )

        ZenSessionBlock(state)

        GroupLabel("SCHEDULE")
        GroupCard {
            ToggleRow(
                title = "Turn on by itself",
                subtitle = if (ex.schedOn) {
                    "Every day, ${fmtTime(ex.schedStart)} to ${fmtTime(ex.schedEnd)}"
                } else {
                    "Pick daily hours for Focus"
                },
                checked = ex.schedOn,
                onChange = { ex.updateSchedOn(it) }
            ) { tint -> GlyphIcon(Glyph.RECENT, tint, Modifier.size(20.dp)) }
            if (ex.schedOn) {
                RowDivider()
                TimeStepper("Starts", ex.schedStart) { ex.updateSchedStart(it) }
                RowDivider()
                TimeStepper("Ends", ex.schedEnd) { ex.updateSchedEnd(it) }
            }
        }
        Footer(
            "Focus turns on and off at these times every day. " +
                "If you switch it off during the hours, it stays off until tomorrow."
        )
    }
}

@Composable
private fun TimeStepper(title: String, minutes: Int, onChange: (Int) -> Unit) {
    val theme = LocalTheme.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MistText(
            text = title,
            modifier = Modifier.weight(1f),
            style = TextStyle(color = theme.text, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        )
        StepButton("\u2212") { onChange((minutes - 30 + 1440) % 1440) }
        MistText(
            text = fmtTime(minutes),
            modifier = Modifier.width(92.dp),
            style = TextStyle(color = theme.dim, fontSize = 15.sp, textAlign = TextAlign.Center)
        )
        StepButton("+") { onChange((minutes + 30) % 1440) }
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    val theme = LocalTheme.current
    Pressable(onClick = onClick) { pressed ->
        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(theme.text.copy(alpha = 0.08f))
                .alpha(if (pressed) 0.5f else 1f),
            contentAlignment = Alignment.Center
        ) {
            MistText(
                text = label,
                style = TextStyle(color = theme.text, fontSize = 20.sp, fontWeight = FontWeight.Medium)
            )
        }
    }
}

// ---------------------------------------------------------------- Search page

@Composable
internal fun SearchPage(state: LauncherState) {
    val context = LocalContext.current
    val ex = state.extras
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        ex.refresh()
        if (granted) {
            ex.updateSearchContacts(true)
        } else {
            Toast.makeText(context, "Contacts permission was not given", Toast.LENGTH_SHORT).show()
        }
    }

    PageScaffold(title = "Search", subtitle = "What the search bar can find") {
        GroupLabel("EXTRA RESULTS")
        GroupCard {
            ToggleRow(
                title = "Calculator",
                subtitle = "Type 12*45 or (3+4)x5 to see the answer",
                checked = ex.searchMath,
                onChange = { ex.updateSearchMath(it) }
            ) { tint -> GlyphIcon(Glyph.SEARCH, tint, Modifier.size(20.dp)) }
            RowDivider()
            ToggleRow(
                title = "Contacts",
                subtitle = if (ex.contactsGranted) "Tap a name to open the dialer" else "Needs contacts permission",
                checked = ex.searchContacts && ex.contactsGranted,
                onChange = { on ->
                    if (!on) {
                        ex.updateSearchContacts(false)
                    } else if (ex.contactsGranted) {
                        ex.updateSearchContacts(true)
                    } else {
                        permission.launch(Manifest.permission.READ_CONTACTS)
                    }
                }
            ) { tint -> GlyphIcon(Glyph.STAR, tint, Modifier.size(20.dp)) }
            RowDivider()
            ToggleRow(
                title = "Search the web",
                subtitle = "Adds a row that opens your browser",
                checked = ex.searchWeb,
                onChange = { ex.updateSearchWeb(it) }
            ) { tint -> GlyphIcon(Glyph.MORE, tint, Modifier.size(20.dp)) }
        }
        Footer("Contacts are read only while you type, and never leave your phone.")

        GroupLabel("SMART ROWS")
        GroupCard {
            ToggleRow(
                title = "Numbers & links",
                subtitle = "Type a number to call, SMS or WhatsApp it, or a site to open it",
                checked = ex.searchPhone,
                onChange = { ex.updateSearchPhone(it) }
            ) { tint -> GlyphIcon(Glyph.STAR, tint, Modifier.size(20.dp)) }
            RowDivider()
            ToggleRow(
                title = "Unit converter",
                subtitle = "Try 5 km to mi, 70 kg in lb or 30 c to f",
                checked = ex.searchUnits,
                onChange = { ex.updateSearchUnits(it) }
            ) { tint -> GlyphIcon(Glyph.SEARCH, tint, Modifier.size(20.dp)) }
            RowDivider()
            ToggleRow(
                title = "Timer & alarm",
                subtitle = "Try timer 10 or alarm 6:30 am",
                checked = ex.searchTimer,
                onChange = { ex.updateSearchTimer(it) }
            ) { tint -> GlyphIcon(Glyph.RECENT, tint, Modifier.size(20.dp)) }
            RowDivider()
            ToggleRow(
                title = "Phone settings",
                subtitle = "Type wifi, battery or storage to jump straight there",
                checked = ex.searchSettings,
                onChange = { ex.updateSearchSettings(it) }
            ) { tint -> GlyphIcon(Glyph.SETTINGS, tint, Modifier.size(20.dp)) }
            RowDivider()
            ToggleRow(
                title = "Often used apps",
                subtitle = "Your most opened apps show up when search is empty",
                checked = ex.frequentOn,
                onChange = { ex.updateFrequentOn(it) }
            ) { tint -> GlyphIcon(Glyph.STAR, tint, Modifier.size(20.dp)) }
            RowDivider()
            ToggleRow(
                title = "Clipboard row",
                subtitle = "Tap to search or act on what you copied",
                checked = ex.clipboardRow,
                onChange = { ex.updateClipboardRow(it) }
            ) { tint -> GlyphIcon(Glyph.MORE, tint, Modifier.size(20.dp)) }
        }
        Footer("Calculator, converter, timer and settings work fully offline.")

        SearchRowsBlock()
    }
}

// ---------------------------------------------------------------- Gestures page

@Composable
internal fun GesturesPage(state: LauncherState) {
    val context = LocalContext.current
    val ex = state.extras
    PageScaffold(title = "Gestures", subtitle = "Quick actions on the home screen") {
        GroupLabel("LOCK SCREEN")
        GroupCard {
            ToggleRow(
                title = "Double-tap to lock",
                subtitle = "Double-tap empty space on home to lock the phone",
                checked = ex.doubleTapLock,
                onChange = { on ->
                    ex.setDoubleTap(on)
                    if (on && !ex.adminActive) {
                        runCatching { context.startActivity(ex.adminIntent()) }
                    }
                }
            ) { tint -> GlyphIcon(Glyph.SETTINGS, tint, Modifier.size(20.dp)) }
            if (ex.doubleTapLock && !ex.adminActive) {
                RowDivider()
                NavRow(
                    title = "Allow device admin",
                    subtitle = "Needed once, only to lock the screen",
                    onClick = { runCatching { context.startActivity(ex.adminIntent()) } }
                ) { tint -> GlyphIcon(Glyph.HIDDEN, tint, Modifier.size(20.dp)) }
            }
        }
        Footer(
            "This asks for Android's device admin permission, but only the lock-screen part. " +
                "Turning the switch off removes it again, so the app can be uninstalled normally."
        )

        GestureActionsBlock(state)
    }
}

// ---------------------------------------------------------------- Backup page

@Composable
internal fun BackupPage(state: LauncherState) {
    val context = LocalContext.current

    val saver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            val ok = runCatching {
                val json = state.backupJson()
                context.contentResolver.openOutputStream(uri)!!.use { it.write(json.toByteArray()) }
                true
            }.getOrDefault(false)
            Toast.makeText(
                context,
                if (ok) "Backup saved" else "Couldn't save the backup",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
            }.getOrNull()
            val count = if (text == null) -1 else runCatching { state.restoreBackup(text) }.getOrDefault(-1)
            if (count < 0) {
                Toast.makeText(context, "That is not a Mist backup file", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Restored $count settings", Toast.LENGTH_SHORT).show()
                context.findActivity()?.recreate()
            }
        }
    }

    PageScaffold(title = "Backup", subtitle = "Save and restore your setup") {
        GroupLabel("YOUR SETUP")
        GroupCard {
            NavRow(
                title = "Save backup",
                subtitle = "Pins, folders, positions, theme and every setting in one file",
                onClick = { saver.launch("mist-backup.json") }
            ) { tint -> GlyphIcon(Glyph.RECENT, tint, Modifier.size(20.dp)) }
            RowDivider()
            NavRow(
                title = "Restore backup",
                subtitle = "Pick a Mist backup file",
                onClick = { picker.launch(arrayOf("application/json", "text/plain", "*/*")) }
            ) { tint -> GlyphIcon(Glyph.RECENT, tint, Modifier.size(20.dp)) }
        }
        Footer(
            "Keep the file somewhere safe (Drive, Downloads). After installing a new build, " +
                "restore it and everything comes back. Restoring replaces your current settings."
        )
    }
}

// ---------------------------------------------------------------- App list page extras

@Composable
internal fun HiddenLockBlock(state: LauncherState) {
    val context = LocalContext.current
    val ex = state.extras
    GroupLabel("HIDDEN APPS")
    GroupCard {
        ToggleRow(
            title = "Lock hidden apps",
            subtitle = "Fingerprint or screen lock to open the hidden list",
            checked = ex.hiddenLock,
            onChange = { want ->
                if (!Biometrics.available(context)) {
                    Toast.makeText(
                        context,
                        "Set a screen lock or fingerprint in phone settings first",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    state.withAuth(if (want) "Turn on hidden apps lock" else "Turn off hidden apps lock") {
                        ex.updateHiddenLock(want)
                    }
                }
            }
        ) { tint -> GlyphIcon(Glyph.HIDDEN, tint, Modifier.size(20.dp)) }
    }
    Footer("Uses the same fingerprint or PIN as your phone. Hidden apps stay out of search either way.")
}

@Composable
internal fun ShortcutsBlock(state: LauncherState) {
    val ex = state.extras
    GroupLabel("LONG-PRESS MENU")
    GroupCard {
        ToggleRow(
            title = "App shortcuts",
            subtitle = "Show an app's own shortcuts, like New chat",
            checked = ex.shortcutsOn,
            onChange = { ex.updateShortcutsOn(it) }
        ) { tint -> GlyphIcon(Glyph.DOTS, tint, Modifier.size(20.dp)) }
    }
    Footer("Mist has to be your default home app for Android to share these shortcuts.")
}

// ---------------------------------------------------------------- Usage page extras

@Composable
internal fun UsageExtras(state: LauncherState) {
    val context = LocalContext.current
    val theme = LocalTheme.current
    val ex = state.extras
    val byPackage = remember(state.apps) { state.apps.groupBy { it.packageName } }
    fun nameOf(pkg: String): String = byPackage[pkg]?.firstOrNull()?.label ?: pkg

    GroupLabel("PER-APP LIMITS")
    GroupCard {
        if (ex.appLimits.isEmpty()) {
            MistText(
                text = "No app has its own limit yet",
                modifier = Modifier.padding(16.dp),
                style = TextStyle(color = theme.faint, fontSize = 15.sp)
            )
        } else {
            val entries = ex.appLimits.entries.sortedBy { nameOf(it.key).lowercase() }
            entries.forEachIndexed { index, entry ->
                if (index > 0) RowDivider()
                NavRow(
                    title = nameOf(entry.key),
                    subtitle = "Tap to go back to the default",
                    trailing = fmtMinutes(entry.value),
                    showChevron = false,
                    onClick = { ex.setLimit(entry.key, 0) }
                ) { tint -> GlyphIcon(Glyph.RING, tint, Modifier.size(20.dp)) }
            }
        }
    }
    Footer("Long-press an app and tap Daily limit to give just that app its own limit.")

    GroupLabel("THIS WEEK")
    if (!state.usageAccess) {
        Footer("Grant usage access below to see how much time you spent this week.")
    } else {
        val packages = remember(state.apps) { state.apps.map { it.packageName }.toSet() }
        val report by produceState<WeekReport?>(null, packages) {
            value = withContext(Dispatchers.IO) {
                runCatching { Usage.weekReport(context, packages) }.getOrNull()
            }
        }
        GroupCard {
            val r = report
            if (r == null) {
                MistText(
                    text = "Counting\u2026",
                    modifier = Modifier.padding(16.dp),
                    style = TextStyle(color = theme.faint, fontSize = 15.sp)
                )
            } else {
                WeekChart(r) { pkg -> nameOf(pkg) }
            }
        }
    }
}

@Composable
private fun WeekChart(report: WeekReport, nameOf: (String) -> String) {
    val theme = LocalTheme.current
    val maxMin = (report.days.maxOrNull() ?: 0).coerceAtLeast(1)
    val total = report.days.sum()
    val letters = remember {
        val fmt = SimpleDateFormat("EEEEE", Locale.getDefault())
        (6 downTo 0).map { back ->
            val c = Calendar.getInstance()
            c.add(Calendar.DAY_OF_YEAR, -back)
            fmt.format(c.time)
        }
    }

    Column(Modifier.padding(16.dp)) {
        MistText(
            text = "Total ${fmtMinutes(total)} \u00B7 about ${fmtMinutes(total / 7)} a day",
            style = TextStyle(color = theme.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 16.dp)
                .height(120.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            report.days.forEachIndexed { i, minutes ->
                Column(
                    Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    val barHeight = (84f * minutes / maxMin).coerceAtLeast(4f).dp
                    Box(
                        Modifier
                            .width(18.dp)
                            .height(barHeight)
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (i == report.days.lastIndex) theme.accent else theme.accent.copy(alpha = 0.45f)
                            )
                    )
                    MistText(
                        text = letters.getOrElse(i) { "" },
                        modifier = Modifier.padding(top = 6.dp),
                        style = TextStyle(color = theme.faint, fontSize = 12.sp)
                    )
                }
            }
        }
        if (report.top.isNotEmpty()) {
            MistText(
                text = "MOST USED",
                modifier = Modifier.padding(top = 18.dp, bottom = 6.dp),
                style = TextStyle(color = theme.faint, fontSize = 12.sp, letterSpacing = 1.sp)
            )
            report.top.forEach { (pkg, minutes) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    MistText(
                        text = nameOf(pkg),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                        style = TextStyle(color = theme.text, fontSize = 15.sp)
                    )
                    MistText(
                        text = fmtMinutes(minutes),
                        style = TextStyle(color = theme.dim, fontSize = 15.sp)
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Auto theme (Appearance page)

@Composable
internal fun AutoThemeBlock(state: LauncherState) {
    val ex = state.extras
    val names = remember { Themes.map { it.name } }
    GroupLabel("AUTO THEME")
    GroupCard {
        ToggleRow(
            title = "Change theme by time",
            subtitle = if (ex.autoTheme) {
                "Night ${fmtTime(ex.nightStart)} to ${fmtTime(ex.nightEnd)}"
            } else {
                "A different theme for day and night"
            },
            checked = ex.autoTheme,
            onChange = { ex.updateAutoTheme(it) }
        ) { tint -> GlyphIcon(Glyph.RECENT, tint, Modifier.size(20.dp)) }
        if (ex.autoTheme) {
            RowDivider()
            TimeStepper("Night starts", ex.nightStart) { ex.updateNightStart(it) }
            RowDivider()
            TimeStepper("Night ends", ex.nightEnd) { ex.updateNightEnd(it) }
        }
    }
    if (ex.autoTheme) {
        OptionBlock("DAY THEME", "From ${fmtTime(ex.nightEnd)} until ${fmtTime(ex.nightStart)}.") {
            Chips(names, ex.dayShown(state.themeIndex, names.size), perRow = 4) { ex.updateDayTheme(it) }
        }
        OptionBlock("NIGHT THEME", "From ${fmtTime(ex.nightStart)} until ${fmtTime(ex.nightEnd)}.") {
            Chips(names, ex.nightShown(state.themeIndex, names.size), perRow = 4) { ex.updateNightTheme(it) }
        }
    }
    Footer("Uses fixed times, so it works offline and needs no location permission.")
}
