package com.mist.launcher

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** Ek widget ki pehchaan aur uska asli size (dp, 100% par). */
class WidgetDef(val id: String, val title: String, val about: String, val w: Int, val h: Int)

// Chhote widgets 156dp chaude hain taaki 360dp ki screen par bhi do ek line mein aa jayein; bade 324dp (poori chaudai).
val WidgetDefs: List<WidgetDef> = listOf(
    WidgetDef("clock", "Clock", "Big time and date", 324, 124),
    WidgetDef("focus", "Focus timer", "Pomodoro timer with a progress ring", 156, 232),
    WidgetDef("stats", "Live stats", "Battery temp, storage, RAM and network speed", 156, 232),
    WidgetDef("weather", "Weather", "Temperature for the city you choose", 156, 92),
    WidgetDef("music", "Music player", "Now playing with play, next and previous", 324, 116),
    WidgetDef("calendar", "Calendar", "Today's date and your next events", 324, 128),
    WidgetDef("battery", "Battery", "Battery percentage with a battery icon", 156, 84),
    WidgetDef("ring", "Battery ring", "Battery percentage inside a ring", 84, 84),
    WidgetDef("steps", "Steps", "Steps today with a goal bar", 156, 128),
    WidgetDef("checklist", "Focus checklist", "A small to-do list you can tick off", 324, 184),
    WidgetDef("shortcut", "Settings tile", "Opens the launcher settings", 84, 84)
)

/** Widget ka design: surface, border, accent aur text ke rang. */
class WidgetLook(
    val name: String,
    val top: Color,
    val bottom: Color,
    val border: Color,
    val accent: Color,
    val text: Color,
    val dim: Color,
    val track: Color,
    val caps: Boolean,
    val radius: Int
)

val WidgetLooks: List<WidgetLook> = listOf(
    // Neo: gehra, narm, cyan accent
    WidgetLook("Neo", Color(0xFF272B31), Color(0xFF1B1E23), Color(0xFF353A42), Color(0xFF3BE3F5), Color(0xFFEAF0F6), Color(0xFF8B95A1), Color(0x24FFFFFF), false, 20),
    // Mono: kaala, lal accent, bade akshar wale labels
    WidgetLook("Mono", Color(0xFF1B1B1E), Color(0xFF111113), Color(0xFF2E2E33), Color(0xFFE5322D), Color(0xFFFFFFFF), Color(0xFF8E8E93), Color(0x26FFFFFF), true, 24),
    // Glass: aadha paardarshi
    WidgetLook("Glass", Color(0x80161A20), Color(0x59161A20), Color(0x55FFFFFF), Color(0xFF9EE7FF), Color(0xFFFFFFFF), Color(0xC8FFFFFF), Color(0x38FFFFFF), false, 24),
    // Light: ujla
    WidgetLook("Light", Color(0xFFF8F9FB), Color(0xFFEAEDF1), Color(0xFFD5D9DF), Color(0xFF1E88E5), Color(0xFF14181F), Color(0xFF5F6B7A), Color(0x1A000000), false, 22)
)

val WidgetAccentNames: List<String> = listOf("Auto", "Cyan", "Amber", "Red", "Violet", "Green", "White")

/** Index 0 = "Auto" (design ka apna accent), baaki chune hue rang. */
val WidgetAccents: List<Color?> = listOf(
    null,
    Color(0xFF3BE3F5),
    Color(0xFFFFB020),
    Color(0xFFFF4B3E),
    Color(0xFFA78BFA),
    Color(0xFF4ADE80),
    Color(0xFFE8EAF0)
)

val WidgetFocusMinutes: List<Int> = listOf(15, 25, 45, 60)
val WidgetStepGoals: List<Int> = listOf(5000, 8000, 10000, 12000)

/** Ek widget ki setting: on/off, design, accent, size aur jagah (sab save hote hain). */
class WidgetCfg(private val prefs: SharedPreferences, val id: String) {

    var on by mutableStateOf(prefs.getBoolean(key("on"), false))
        private set

    var look by mutableIntStateOf(prefs.getInt(key("look"), 0).coerceIn(0, WidgetLooks.size - 1))
        private set

    var accent by mutableIntStateOf(prefs.getInt(key("accent"), 0).coerceIn(0, WidgetAccents.size - 1))
        private set

    var scale by mutableFloatStateOf(prefs.getFloat(key("scale"), 1f).coerceIn(SCALE_MIN, SCALE_MAX))
        private set

    /** Jagah (dp, screen ke top-left se); -1 = default jagah. */
    var x by mutableFloatStateOf(prefs.getFloat(key("x"), -1f))
        private set

    var y by mutableFloatStateOf(prefs.getFloat(key("y"), -1f))
        private set

    private fun key(name: String) = "w_${id}_$name"

    val custom: Boolean
        get() = x >= 0f && y >= 0f

    fun updateOn(v: Boolean) {
        on = v
        prefs.edit().putBoolean(key("on"), v).apply()
    }

    fun updateLook(v: Int) {
        look = v.coerceIn(0, WidgetLooks.size - 1)
        prefs.edit().putInt(key("look"), look).apply()
    }

    fun updateAccent(v: Int) {
        accent = v.coerceIn(0, WidgetAccents.size - 1)
        prefs.edit().putInt(key("accent"), accent).apply()
    }

    fun updateScale(v: Float) {
        scale = v.coerceIn(SCALE_MIN, SCALE_MAX)
        prefs.edit().putFloat(key("scale"), scale).apply()
    }

    /** Drag ke dauran (abhi save nahi). */
    fun moveTo(xDp: Float, yDp: Float) {
        x = xDp
        y = yDp
    }

    fun savePos() {
        prefs.edit().putFloat(key("x"), x).putFloat(key("y"), y).apply()
    }

    fun resetPos() {
        x = -1f
        y = -1f
        savePos()
    }

    /** Design, accent, size aur jagah wapas default (on/off nahi badalta). */
    fun resetLook() {
        updateLook(0)
        updateAccent(0)
        updateScale(1f)
        resetPos()
    }

    companion object {
        const val SCALE_MIN = 0.6f
        const val SCALE_MAX = 1.5f
    }
}

/** Saare widgets ka state: har widget ki WidgetCfg + un widgets ka apna data (city, timer, tasks...). */
class WidgetStore(private val prefs: SharedPreferences) {

    val cfgs: Map<String, WidgetCfg> = WidgetDefs.associate { it.id to WidgetCfg(prefs, it.id) }

    fun cfg(id: String): WidgetCfg = cfgs.getValue(id)

    /** Sab widgets ek saath home par dikhe / chhupe. */
    var master by mutableStateOf(prefs.getBoolean("w_master", true))
        private set

    /** true = widgets ko ungli se khiska sakte hain. */
    var moveMode by mutableStateOf(false)

    val activeCount: Int
        get() = cfgs.values.count { it.on }

    val anyCustom: Boolean
        get() = cfgs.values.any { it.custom }

    fun updateMaster(v: Boolean) {
        master = v
        prefs.edit().putBoolean("w_master", v).apply()
    }

    fun savePositions() {
        cfgs.values.forEach { it.savePos() }
    }

    fun resetPositions() {
        cfgs.values.forEach { it.resetPos() }
    }

    // ---- weather ----

    var weatherCity by mutableStateOf(prefs.getString("w_weather_city", "").orEmpty())
        private set

    var weatherF by mutableStateOf(prefs.getBoolean("w_weather_f", false))
        private set

    /** Aakhri mausam (offline ke liye yaad rakhta hai). */
    var weather by mutableStateOf(readWeather())
        private set

    fun updateWeatherCity(v: String) {
        weatherCity = v.trim().take(40)
        prefs.edit().putString("w_weather_city", weatherCity).apply()
        weather = null
        prefs.edit().remove("w_weather_last").apply()
    }

    fun updateWeatherF(v: Boolean) {
        weatherF = v
        prefs.edit().putBoolean("w_weather_f", v).apply()
        weather = null
        prefs.edit().remove("w_weather_last").apply()
    }

    fun saveWeather(w: WeatherNow) {
        weather = w
        prefs.edit().putString("w_weather_last", "${w.city}\t${w.temp}\t${w.code}\t${w.at}").apply()
    }

    private fun readWeather(): WeatherNow? {
        val p = prefs.getString("w_weather_last", "").orEmpty().split("\t")
        if (p.size != 4) return null
        val t = p[1].toFloatOrNull() ?: return null
        val c = p[2].toIntOrNull() ?: return null
        val at = p[3].toLongOrNull() ?: return null
        return WeatherNow(p[0], t, c, at)
    }

    // ---- focus timer ----

    var focusMinutes by mutableIntStateOf(prefs.getInt("w_focus_min", 25).coerceIn(1, 180))
        private set

    var focusLabel by mutableStateOf(prefs.getString("w_focus_label", "Deep work").orEmpty())
        private set

    var focusRunning by mutableStateOf(prefs.getBoolean("w_focus_run", false))
        private set

    /** Chalte hue timer ke khatam hone ka waqt (ms). */
    var focusEndAt by mutableStateOf(prefs.getLong("w_focus_end", 0L))
        private set

    /** Ruke hue timer mein bacha waqt (ms). */
    var focusLeft by mutableStateOf(prefs.getLong("w_focus_left", focusMinutes * 60_000L))
        private set

    fun updateFocusMinutes(v: Int) {
        focusMinutes = v.coerceIn(1, 180)
        prefs.edit().putInt("w_focus_min", focusMinutes).apply()
        focusResetTimer()
    }

    fun updateFocusLabel(v: String) {
        focusLabel = v.trim().take(30)
        prefs.edit().putString("w_focus_label", focusLabel).apply()
    }

    fun focusStart(now: Long) {
        focusEndAt = now + focusLeft
        focusRunning = true
        saveFocus()
    }

    fun focusPause(now: Long) {
        focusLeft = WidgetMath.focusRemaining(true, focusEndAt, 0L, now)
        focusRunning = false
        saveFocus()
    }

    fun focusResetTimer() {
        focusRunning = false
        focusLeft = focusMinutes * 60_000L
        saveFocus()
    }

    private fun saveFocus() {
        prefs.edit()
            .putBoolean("w_focus_run", focusRunning)
            .putLong("w_focus_end", focusEndAt)
            .putLong("w_focus_left", focusLeft)
            .apply()
    }

    // ---- steps ----

    var stepGoal by mutableIntStateOf(prefs.getInt("w_steps_goal", 8000).coerceIn(1000, 50000))
        private set

    /** Aaj ke steps (screen ke liye). */
    var stepsToday by mutableStateOf(0L)
        private set

    fun updateStepGoal(v: Int) {
        stepGoal = v.coerceIn(1000, 50000)
        prefs.edit().putInt("w_steps_goal", stepGoal).apply()
    }

    /** Sensor ki nayi value (phone chalu hone se ab tak ke steps). */
    fun onStepCounter(counter: Long, day: Int) {
        val old = WidgetMath.stepsDecode(prefs.getString("w_steps_state", "").orEmpty())
        val next = WidgetMath.stepUpdate(old, counter, day)
        prefs.edit().putString("w_steps_state", WidgetMath.stepsEncode(next)).apply()
        stepsToday = WidgetMath.stepsToday(next)
    }

    // ---- checklist ----

    var checklist by mutableStateOf(WidgetMath.checkDecode(prefs.getString("w_check", "").orEmpty()))
        private set

    fun checkAdd(text: String) {
        val t = text.trim().take(60)
        if (t.isEmpty() || checklist.size >= MAX_TASKS) return
        storeChecklist(checklist + CheckItem(t, false))
    }

    fun checkToggle(index: Int) {
        if (index !in checklist.indices) return
        storeChecklist(checklist.mapIndexed { i, item -> if (i == index) CheckItem(item.text, !item.done) else item })
    }

    fun checkRemove(index: Int) {
        if (index !in checklist.indices) return
        storeChecklist(checklist.filterIndexed { i, _ -> i != index })
    }

    fun checkClearDone() {
        storeChecklist(checklist.filter { !it.done })
    }

    private fun storeChecklist(list: List<CheckItem>) {
        checklist = list
        prefs.edit().putString("w_check", WidgetMath.checkEncode(list)).apply()
    }

    companion object {
        const val MAX_TASKS = 12
    }
}
