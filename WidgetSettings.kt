package com.mist.launcher

import android.Manifest
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/** Settings > Widgets: kaun se widgets home par hon, aur har ek ka design, rang, size aur jagah. */
@Composable
fun WidgetsPage(state: LauncherState) {
    val store = state.widgets
    val context = LocalContext.current
    PageScaffold(title = "Widgets", subtitle = "Clock, timer, stats, weather and more on your home screen") {
        GroupLabel("HOME SCREEN")
        GroupCard {
            ToggleRow(
                title = "Show widgets",
                subtitle = "${store.activeCount} of ${WidgetDefs.size} added",
                checked = store.master,
                onChange = { store.updateMaster(it) }
            ) { tint -> SGlyphIcon(SGlyph.PALETTE, tint, Modifier.size(20.dp)) }
        }

        WidgetBoxBlock()

        GroupLabel("ADD WIDGETS")
        GroupCard {
            WidgetDefs.forEachIndexed { index, def ->
                if (index > 0) RowDivider()
                val cfg = store.cfg(def.id)
                NavRow(
                    title = def.title,
                    subtitle = if (cfg.on) {
                        "On \u00B7 ${WidgetLooks[cfg.look].name} \u00B7 ${pctOf(cfg.scale)}"
                    } else {
                        def.about
                    },
                    onClick = { state.settingsPage = "widget:${def.id}" },
                    trailing = if (cfg.on) null else "Off"
                ) { tint -> SGlyphIcon(SGlyph.APPS, tint, Modifier.size(20.dp)) }
            }
        }

        GroupLabel("LAYOUT")
        GroupCard {
            NavRow(
                title = "Move widgets",
                subtitle = "Drag them anywhere on the home screen",
                onClick = {
                    if (store.activeCount == 0) {
                        Toast.makeText(context, "Add a widget first", Toast.LENGTH_SHORT).show()
                    } else {
                        state.startWidgetMove()
                    }
                }
            ) { tint -> SGlyphIcon(SGlyph.HOME, tint, Modifier.size(20.dp)) }
            if (store.anyCustom) {
                RowDivider()
                NavRow(
                    title = "Reset positions",
                    subtitle = "Put all widgets back in their default places",
                    onClick = { store.resetPositions() }
                ) { tint -> SGlyphIcon(SGlyph.BACK, tint, Modifier.size(20.dp)) }
            }
        }
        Footer("Tip: hold any widget on the home screen to move it.")
    }
}

/** Ek widget ki settings: on/off, design, accent, size, jagah aur uska apna data (city, timer, tasks...). */
@Composable
fun WidgetDetailPage(state: LauncherState, id: String) {
    val def = WidgetDefs.firstOrNull { it.id == id }
    if (def == null) {
        WidgetsPage(state)
        return
    }
    val store = state.widgets
    val cfg = store.cfg(id)
    val context = LocalContext.current

    PageScaffold(title = def.title, subtitle = def.about) {
        GroupLabel("WIDGET")
        GroupCard {
            ToggleRow(
                title = "Show on home",
                subtitle = if (cfg.on) "Added to your home screen" else "Not added",
                checked = cfg.on,
                onChange = { cfg.updateOn(it) }
            ) { tint -> SGlyphIcon(SGlyph.APPS, tint, Modifier.size(20.dp)) }
        }

        OptionBlock("DESIGN", "Neo is soft and dark, Mono is black with bold labels, Glass is see-through, Light is bright.") {
            Chips(WidgetLooks.map { it.name }, cfg.look, perRow = 4) { cfg.updateLook(it) }
        }

        OptionBlock("ACCENT COLOUR", "Auto uses the colour that belongs to the design.") {
            Chips(WidgetAccentNames, cfg.accent, perRow = 4) { cfg.updateAccent(it) }
        }

        OptionBlock("SIZE  \u00B7  ${pctOf(cfg.scale)}", "Make this widget smaller or bigger. Everything inside grows with it.") {
            SizeSlider(
                value = cfg.scale,
                min = WidgetCfg.SCALE_MIN,
                max = WidgetCfg.SCALE_MAX
            ) { cfg.updateScale(snap(it)) }
        }

        when (id) {
            "weather" -> WeatherSettings(store)
            "focus" -> FocusSettings(store)
            "steps" -> StepsSettings(store)
            "checklist" -> ChecklistSettings(store)
            "calendar" -> CalendarSettings()
            "music" -> MusicSettings()
        }

        GroupLabel("POSITION")
        GroupCard {
            NavRow(
                title = "Move widgets",
                subtitle = "Drag this and the other widgets on the home screen",
                onClick = {
                    if (!cfg.on) {
                        Toast.makeText(context, "Turn this widget on first", Toast.LENGTH_SHORT).show()
                    } else {
                        state.startWidgetMove()
                    }
                }
            ) { tint -> SGlyphIcon(SGlyph.HOME, tint, Modifier.size(20.dp)) }
            if (cfg.custom) {
                RowDivider()
                NavRow(
                    title = "Reset position",
                    subtitle = "Back to its default place",
                    onClick = { cfg.resetPos() }
                ) { tint -> SGlyphIcon(SGlyph.BACK, tint, Modifier.size(20.dp)) }
            }
            RowDivider()
            NavRow(
                title = "Reset design and size",
                subtitle = "Neo design, automatic accent, 100%",
                onClick = { cfg.resetLook() }
            ) { tint -> SGlyphIcon(SGlyph.BACK, tint, Modifier.size(20.dp)) }
        }
    }
}

// ------------------------------------------------------------------ widget-specific settings

@Composable
private fun ColumnScope.WeatherSettings(store: WidgetStore) {
    OptionBlock("CITY", "Type a city and tap Save. Weather comes from open-meteo.com and needs internet.") {
        SettingsField(
            initial = store.weatherCity,
            hint = "e.g. Delhi",
            button = "Save"
        ) { store.updateWeatherCity(it) }
    }
    OptionBlock("TEMPERATURE UNIT", null) {
        Chips(listOf("Celsius \u00B0C", "Fahrenheit \u00B0F"), if (store.weatherF) 1 else 0, perRow = 2) {
            store.updateWeatherF(it == 1)
        }
    }
}

@Composable
private fun ColumnScope.FocusSettings(store: WidgetStore) {
    OptionBlock("SESSION LENGTH", "Changing the length resets the timer.") {
        Chips(
            WidgetFocusMinutes.map { "$it min" },
            WidgetFocusMinutes.indexOf(store.focusMinutes).coerceAtLeast(0),
            perRow = 4
        ) { store.updateFocusMinutes(WidgetFocusMinutes[it]) }
    }
    OptionBlock("WHAT ARE YOU WORKING ON", "Shown under the ring, e.g. Writing: Chapter 4.") {
        SettingsField(
            initial = store.focusLabel,
            hint = "Deep work",
            button = "Save"
        ) { store.updateFocusLabel(it) }
    }
}

@Composable
private fun ColumnScope.StepsSettings(store: WidgetStore) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(WidgetData.hasStepPermission(context)) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
    }
    OptionBlock("DAILY GOAL", "Steps are counted from the first time the launcher reads your phone's step sensor each day.") {
        Chips(
            WidgetStepGoals.map { String.format(Locale.US, "%,d", it) },
            WidgetStepGoals.indexOf(store.stepGoal).coerceAtLeast(0),
            perRow = 4
        ) { store.updateStepGoal(WidgetStepGoals[it]) }
    }
    GroupCard {
        NavRow(
            title = "Step counting permission",
            subtitle = if (granted) "Allowed" else "Tap to allow",
            onClick = {
                if (!granted) request.launch(Manifest.permission.ACTIVITY_RECOGNITION)
            },
            showChevron = !granted
        ) { tint -> SGlyphIcon(SGlyph.BELL, tint, Modifier.size(20.dp)) }
    }
}

@Composable
private fun ColumnScope.ChecklistSettings(store: WidgetStore) {
    OptionBlock("ADD A TASK", "Up to ${WidgetStore.MAX_TASKS} tasks. You can also add and tick tasks right on the widget.") {
        SettingsField(initial = "", hint = "New task", button = "Add") { store.checkAdd(it) }
    }
    if (store.checklist.isNotEmpty()) {
        GroupLabel("TASKS")
        GroupCard {
            store.checklist.forEachIndexed { index, item ->
                if (index > 0) RowDivider()
                ToggleRow(
                    title = item.text,
                    subtitle = if (item.done) "Done" else "Not done",
                    checked = item.done,
                    onChange = { store.checkToggle(index) }
                ) { tint -> SGlyphIcon(SGlyph.APPS, tint, Modifier.size(20.dp)) }
            }
            RowDivider()
            NavRow(
                title = "Remove finished tasks",
                subtitle = null,
                onClick = { store.checkClearDone() },
                showChevron = false
            ) { tint -> SGlyphIcon(SGlyph.CLOSE, tint, Modifier.size(20.dp)) }
            RowDivider()
            NavRow(
                title = "Remove all tasks",
                subtitle = null,
                onClick = {
                    while (store.checklist.isNotEmpty()) store.checkRemove(0)
                },
                showChevron = false
            ) { tint -> SGlyphIcon(SGlyph.CLOSE, tint, Modifier.size(20.dp)) }
        }
    }
}

@Composable
private fun ColumnScope.CalendarSettings() {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(WidgetData.hasCalendar(context)) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
    }
    GroupLabel("PERMISSION")
    GroupCard {
        NavRow(
            title = "Calendar access",
            subtitle = if (granted) "Allowed: next events show on the widget" else "Tap to allow reading your calendar",
            onClick = {
                if (!granted) request.launch(Manifest.permission.READ_CALENDAR)
            },
            showChevron = !granted
        ) { tint -> SGlyphIcon(SGlyph.BELL, tint, Modifier.size(20.dp)) }
    }
}

@Composable
private fun ColumnScope.MusicSettings() {
    val context = LocalContext.current
    val granted = WidgetData.hasMediaAccess(context)
    GroupLabel("PERMISSION")
    GroupCard {
        NavRow(
            title = "Notification access",
            subtitle = if (granted) "Allowed: the widget can show and control your music" else "Needed to see what is playing. Tap to open the setting",
            onClick = {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            },
            showChevron = !granted
        ) { tint -> SGlyphIcon(SGlyph.HEADPHONES, tint, Modifier.size(20.dp)) }
    }
}

/** Text field + button (city, task, label). Enter dabane par bhi submit hota hai. */
@Composable
private fun SettingsField(initial: String, hint: String, button: String, onSubmit: (String) -> Unit) {
    val theme = LocalTheme.current
    var text by remember(initial) { mutableStateOf(initial) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(
            value = text,
            onValueChange = { text = it.take(40) },
            singleLine = true,
            textStyle = TextStyle(color = theme.text, fontSize = 16.sp),
            cursorBrush = SolidColor(theme.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                onSubmit(text)
                if (initial.isEmpty()) text = ""
            }),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(theme.text.copy(alpha = 0.07f))
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (text.isEmpty()) {
                        MistText(text = hint, style = TextStyle(color = theme.faint, fontSize = 16.sp))
                    }
                    inner()
                }
            }
        )
        Spacer(Modifier.width(8.dp))
        Pressable(onClick = {
            onSubmit(text)
            if (initial.isEmpty()) text = ""
        }) { pressed ->
            Box(
                Modifier
                    .height(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(theme.accent)
                    .padding(horizontal = 18.dp)
                    .alpha(if (pressed) 0.6f else 1f),
                contentAlignment = Alignment.Center
            ) {
                MistText(
                    text = button,
                    style = TextStyle(color = theme.onAccent, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                )
            }
        }
    }
}
