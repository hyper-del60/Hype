package com.mist.launcher

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import android.Manifest
import android.app.Activity
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.net.Uri
import android.os.Process
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.telephony.TelephonyManager
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

/** Double-tap lock ke liye device admin (sirf "force-lock" ki ijazat, aur kuch nahi). */
class MistAdminReceiver : DeviceAdminReceiver()

fun Context.findActivity(): Activity? {
    var c: Context = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** 12:30 PM jaisa time (minute-of-day se). */
fun fmtTime(minuteOfDay: Int): String {
    val h = (minuteOfDay / 60) % 24
    val m = minuteOfDay % 60
    val ap = if (h < 12) "AM" else "PM"
    val h12 = if (h % 12 == 0) 12 else h % 12
    return "$h12:${m.toString().padStart(2, '0')} $ap"
}

fun fmtMinutes(min: Int): String =
    if (min >= 60) "${min / 60}h ${min % 60}m" else "$min min"

/**
 * Naye features ki saari settings ek jagah (LauncherState.extras).
 * Sab kuch usi "mist_launcher" prefs mein save hota hai, isliye Backup mein apne aap aa jaata hai.
 */
class ExtraSettings(private val context: Context, private val prefs: SharedPreferences) {

    // ---------------------------------------------------------------- search + shortcuts

    var searchMath by mutableStateOf(prefs.getBoolean(K_MATH, true))
        private set

    var searchWeb by mutableStateOf(prefs.getBoolean(K_WEB, true))
        private set

    var searchContacts by mutableStateOf(prefs.getBoolean(K_CONTACTS, false))
        private set

    var shortcutsOn by mutableStateOf(prefs.getBoolean(K_SHORTCUTS, true))
        private set

    var searchPhone by mutableStateOf(prefs.getBoolean(K_PHONE, true))
        private set

    var searchUnits by mutableStateOf(prefs.getBoolean(K_UNITS, true))
        private set

    var searchTimer by mutableStateOf(prefs.getBoolean(K_TIMER, true))
        private set

    var searchSettings by mutableStateOf(prefs.getBoolean(K_SYS, true))
        private set

    fun updateSearchPhone(v: Boolean) {
        searchPhone = v
        prefs.edit().putBoolean(K_PHONE, v).apply()
    }

    fun updateSearchUnits(v: Boolean) {
        searchUnits = v
        prefs.edit().putBoolean(K_UNITS, v).apply()
    }

    fun updateSearchTimer(v: Boolean) {
        searchTimer = v
        prefs.edit().putBoolean(K_TIMER, v).apply()
    }

    fun updateSearchSettings(v: Boolean) {
        searchSettings = v
        prefs.edit().putBoolean(K_SYS, v).apply()
    }

    var frequentOn by mutableStateOf(prefs.getBoolean(K_FREQ, true))
        private set

    var clipboardRow by mutableStateOf(prefs.getBoolean(K_CLIP, true))
        private set

    var notifCounts by mutableStateOf(prefs.getBoolean(K_NCOUNT, true))
        private set

    fun updateFrequentOn(v: Boolean) {
        frequentOn = v
        prefs.edit().putBoolean(K_FREQ, v).apply()
    }

    fun updateClipboardRow(v: Boolean) {
        clipboardRow = v
        prefs.edit().putBoolean(K_CLIP, v).apply()
    }

    fun updateNotifCounts(v: Boolean) {
        notifCounts = v
        prefs.edit().putBoolean(K_NCOUNT, v).apply()
    }

    // ---- aksar use hone wale apps (search khulte hi dikhte hain) ----

    private var launchCounts by mutableStateOf(readCounts())

    private fun readCounts(): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        runCatching {
            val obj = JSONObject(prefs.getString(K_COUNTS, "{}") ?: "{}")
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optInt(k, 0)
                if (v > 0) out[k] = v
            }
        }
        return out
    }

    /** App khulne par ek ginti badhao. Bahut badi hone par sab aadhi, taaki naye apps bhi upar aa sakein. */
    fun recordLaunch(key: String) {
        val m = LinkedHashMap(launchCounts)
        m[key] = (m[key] ?: 0) + 1
        if (m.values.sum() > 300) {
            val it = m.entries.iterator()
            while (it.hasNext()) {
                val e = it.next()
                val half = e.value / 2
                if (half <= 0) it.remove() else e.setValue(half)
            }
        }
        launchCounts = m
        prefs.edit().putString(K_COUNTS, JSONObject(m).toString()).apply()
    }

    /** Kam se kam 2 baar khule apps, sabse zyada wale pehle. */
    fun frequentKeys(limit: Int): List<String> =
        launchCounts.entries
            .filter { it.value >= 2 }
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key }

    // ---- theme time ke hisaab se ----

    var autoTheme by mutableStateOf(prefs.getBoolean(K_AT, false))
        private set

    var dayTheme by mutableIntStateOf(prefs.getInt(K_AT_DAY, -1))
        private set

    var nightTheme by mutableIntStateOf(prefs.getInt(K_AT_NIGHT, -1))
        private set

    var nightStart by mutableIntStateOf(prefs.getInt(K_AT_FROM, 19 * 60))
        private set

    var nightEnd by mutableIntStateOf(prefs.getInt(K_AT_TO, 6 * 60))
        private set

    fun updateAutoTheme(v: Boolean) {
        autoTheme = v
        prefs.edit().putBoolean(K_AT, v).apply()
    }

    fun updateDayTheme(i: Int) {
        dayTheme = i
        prefs.edit().putInt(K_AT_DAY, i).apply()
    }

    fun updateNightTheme(i: Int) {
        nightTheme = i
        prefs.edit().putInt(K_AT_NIGHT, i).apply()
    }

    fun updateNightStart(min: Int) {
        nightStart = min
        prefs.edit().putInt(K_AT_FROM, min).apply()
    }

    fun updateNightEnd(min: Int) {
        nightEnd = min
        prefs.edit().putInt(K_AT_TO, min).apply()
    }

    private fun isNightNow(): Boolean {
        if (nightStart == nightEnd) return false
        val now = nowMin
        return if (nightStart < nightEnd) {
            now >= nightStart && now < nightEnd
        } else {
            now >= nightStart || now < nightEnd
        }
    }

    /** Din/raat ka jo theme chunna ho (-1 = Appearance mein chuna hua). */
    fun dayShown(manual: Int, count: Int): Int = if (dayTheme in 0 until count) dayTheme else manual

    fun nightShown(manual: Int, count: Int): Int {
        if (nightTheme in 0 until count) return nightTheme
        return if (manual == 0) minOf(3, count - 1) else 0
    }

    /** Ab jo theme dikhna chahiye. Auto band ho to wahi jo Appearance mein chuna hai. */
    fun activeTheme(manual: Int, count: Int): Int {
        if (Zen.oledNow) return count - 1
        if (!autoTheme) return manual
        return if (isNightNow()) nightShown(manual, count) else dayShown(manual, count)
    }

    var contactsGranted by mutableStateOf(hasContactsPermission())
        private set

    private fun hasContactsPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    fun updateSearchMath(v: Boolean) {
        searchMath = v
        prefs.edit().putBoolean(K_MATH, v).apply()
    }

    fun updateSearchWeb(v: Boolean) {
        searchWeb = v
        prefs.edit().putBoolean(K_WEB, v).apply()
    }

    fun updateSearchContacts(v: Boolean) {
        searchContacts = v
        prefs.edit().putBoolean(K_CONTACTS, v).apply()
    }

    fun updateShortcutsOn(v: Boolean) {
        shortcutsOn = v
        prefs.edit().putBoolean(K_SHORTCUTS, v).apply()
    }

    // ---------------------------------------------------------------- per-app limits

    /** package -> daily limit (minute). Jis app ki entry nahi, uspar aam "Usage limits" wali limit lagti hai. */
    var appLimits by mutableStateOf(readLimits())
        private set

    private fun readLimits(): Map<String, Int> {
        val out = LinkedHashMap<String, Int>()
        runCatching {
            val obj = JSONObject(prefs.getString(K_LIMITS, "{}") ?: "{}")
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optInt(k, 0)
                if (v > 0) out[k] = v
            }
        }
        return out
    }

    fun limitFor(pkg: String, default: Int): Int = appLimits[pkg] ?: default

    fun limitLabel(pkg: String, default: Int): String {
        val own = appLimits[pkg]
        return if (own != null) fmtMinutes(own) else "Default"
    }

    fun setLimit(pkg: String, minutes: Int) {
        val m = LinkedHashMap(appLimits)
        if (minutes <= 0) m.remove(pkg) else m[pkg] = minutes
        appLimits = m
        val obj = JSONObject()
        for ((k, v) in m) obj.put(k, v)
        prefs.edit().putString(K_LIMITS, obj.toString()).apply()
    }

    /** Default -> 15 -> 30 -> 60 -> 120 -> Default ... */
    fun cycleLimit(pkg: String) {
        val order = listOf(0, 15, 30, 60, 120)
        val cur = appLimits[pkg] ?: 0
        val next = order[(order.indexOf(cur).coerceAtLeast(0) + 1) % order.size]
        setLimit(pkg, next)
    }

    // ---------------------------------------------------------------- focus schedule

    var schedOn by mutableStateOf(prefs.getBoolean(K_SCHED_ON, false))
        private set

    var schedStart by mutableIntStateOf(prefs.getInt(K_SCHED_START, 9 * 60))
        private set

    var schedEnd by mutableIntStateOf(prefs.getInt(K_SCHED_END, 18 * 60))
        private set

    private var pausedDay by mutableIntStateOf(prefs.getInt(K_SCHED_PAUSED, -1))

    /** Abhi ka minute-of-day; LauncherRoot isse har kuch second mein tick karta hai. */
    var nowMin by mutableIntStateOf(minuteOfDay())
        private set

    fun tick() {
        nowMin = minuteOfDay()
    }

    /** true = schedule ki window chal rahi hai aur aaj ke liye roka nahi gaya. */
    val scheduleActive: Boolean
        get() = schedOn && pausedDay != dayKey() && inWindow(nowMin)

    private fun inWindow(now: Int): Boolean {
        if (schedStart == schedEnd) return false
        return if (schedStart < schedEnd) {
            now >= schedStart && now < schedEnd
        } else {
            now >= schedStart || now < schedEnd
        }
    }

    private fun minuteOfDay(): Int {
        val c = Calendar.getInstance()
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
    }

    private fun dayKey(): Int {
        val c = Calendar.getInstance()
        return c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR)
    }

    fun updateSchedOn(v: Boolean) {
        schedOn = v
        prefs.edit().putBoolean(K_SCHED_ON, v).apply()
        if (v) clearPause()
    }

    fun updateSchedStart(min: Int) {
        schedStart = min
        prefs.edit().putInt(K_SCHED_START, min).apply()
        clearPause()
    }

    fun updateSchedEnd(min: Int) {
        schedEnd = min
        prefs.edit().putInt(K_SCHED_END, min).apply()
        clearPause()
    }

    /** Window ke beech koi haath se Focus band kare to aaj ke liye schedule ruk jaata hai. */
    fun pauseToday() {
        pausedDay = dayKey()
        prefs.edit().putInt(K_SCHED_PAUSED, pausedDay).apply()
    }

    fun clearPause() {
        if (pausedDay == -1) return
        pausedDay = -1
        prefs.edit().putInt(K_SCHED_PAUSED, -1).apply()
    }

    // ---------------------------------------------------------------- hidden apps lock

    var hiddenLock by mutableStateOf(prefs.getBoolean(K_HLOCK, false))
        private set

    fun updateHiddenLock(v: Boolean) {
        hiddenLock = v
        prefs.edit().putBoolean(K_HLOCK, v).apply()
    }

    // ---------------------------------------------------------------- double-tap lock

    var doubleTapLock by mutableStateOf(prefs.getBoolean(K_DT, false))
        private set

    var adminActive by mutableStateOf(isAdmin())
        private set

    private val adminComponent = ComponentName(context, MistAdminReceiver::class.java)

    private fun dpm(): DevicePolicyManager =
        context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager

    private fun isAdmin(): Boolean =
        runCatching { dpm().isAdminActive(ComponentName(context, MistAdminReceiver::class.java)) }
            .getOrDefault(false)

    val doubleTapReady: Boolean
        get() = doubleTapLock && adminActive

    fun setDoubleTap(v: Boolean) {
        doubleTapLock = v
        prefs.edit().putBoolean(K_DT, v).apply()
        if (!v) {
            // Band karte hi admin bhi hata do, taaki app normal tareeke se uninstall ho sake.
            runCatching { dpm().removeActiveAdmin(adminComponent) }
            adminActive = false
        }
    }

    fun adminIntent(): Intent =
        Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
            .putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Mist uses this only to lock the screen when you double-tap the home screen."
            )

    fun lockNow(): Boolean {
        if (!doubleTapReady) return false
        return runCatching { dpm().lockNow() }.isSuccess
    }

    /** Settings / permission screen se wapas aane par status dobara padho. */
    fun refresh() {
        nowMin = minuteOfDay()
        adminActive = isAdmin()
        contactsGranted = hasContactsPermission()
        if (!contactsGranted && searchContacts) updateSearchContacts(false)
    }

    private companion object {
        const val K_MATH = "x_search_math"
        const val K_WEB = "x_search_web"
        const val K_CONTACTS = "x_search_contacts"
        const val K_SHORTCUTS = "x_shortcuts"
        const val K_FREQ = "x_frequent"
        const val K_CLIP = "x_clipboard_row"
        const val K_NCOUNT = "x_notif_counts"
        const val K_COUNTS = "x_launch_counts"
        const val K_AT = "x_auto_theme"
        const val K_AT_DAY = "x_auto_theme_day"
        const val K_AT_NIGHT = "x_auto_theme_night"
        const val K_AT_FROM = "x_auto_theme_from"
        const val K_AT_TO = "x_auto_theme_to"
        const val K_PHONE = "x_search_phone"
        const val K_UNITS = "x_search_units"
        const val K_TIMER = "x_search_timer"
        const val K_SYS = "x_search_sys"
        const val K_LIMITS = "x_app_limits"
        const val K_SCHED_ON = "x_sched_on"
        const val K_SCHED_START = "x_sched_start"
        const val K_SCHED_END = "x_sched_end"
        const val K_SCHED_PAUSED = "x_sched_paused_day"
        const val K_HLOCK = "x_hidden_lock"
        const val K_DT = "x_double_tap_lock"
    }
}

// -------------------------------------------------------------------- app shortcuts

/** Long-press par dikhne wale app shortcuts (jaise WhatsApp ka "New chat"). Launcher default home ho tabhi milte hain. */
object Shortcuts {

    fun forApp(context: Context, pkg: String): List<ShortcutInfo> {
        return try {
            val la = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
            if (!la.hasShortcutHostPermission()) {
                emptyList()
            } else {
                val q = LauncherApps.ShortcutQuery()
                    .setPackage(pkg)
                    .setQueryFlags(
                        LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                            LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
                    )
                val list: List<ShortcutInfo>? = la.getShortcuts(q, Process.myUserHandle())
                list.orEmpty().filter { it.isEnabled }.take(4)
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun label(info: ShortcutInfo): String =
        info.shortLabel?.toString() ?: info.longLabel?.toString() ?: info.id

    fun start(context: Context, info: ShortcutInfo) {
        try {
            val la = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
            la.startShortcut(info, null, null)
        } catch (e: Exception) {
            Toast.makeText(context, "Couldn't open that shortcut", Toast.LENGTH_SHORT).show()
        }
    }
}

// -------------------------------------------------------------------- search helpers

/** "12*45" ya "(3+4)x5" jaisa expression ho to jawab; warna null. */
object QuickMath {

    fun eval(raw: String): String? {
        val s = raw
            .replace('x', '*').replace('X', '*')
            .replace('\u00D7', '*').replace('\u00F7', '/')
            .replace(",", "").replace(" ", "")
        if (s.isEmpty()) return null
        if (!s.any { it in "+-*/%^" }) return null
        if (!s.all { it.isDigit() || it in "+-*/().%^" }) return null
        val v = try {
            Parser(s).parse()
        } catch (e: Exception) {
            return null
        }
        if (v.isNaN() || v.isInfinite()) return null
        return format(v)
    }

    private fun format(v: Double): String {
        if (v == Math.floor(v) && Math.abs(v) < 1e15) return v.toLong().toString()
        return String.format(Locale.US, "%.6f", v).trimEnd('0').trimEnd('.')
    }

    private class Parser(private val s: String) {
        private var i = 0

        fun parse(): Double {
            val v = expr()
            if (i != s.length) throw IllegalArgumentException("extra input")
            return v
        }

        private fun peek(): Char? = if (i < s.length) s[i] else null

        private fun expr(): Double {
            var v = term()
            while (true) {
                val c = peek()
                if (c == '+') { i++; v += term() }
                else if (c == '-') { i++; v -= term() }
                else return v
            }
        }

        private fun term(): Double {
            var v = power()
            while (true) {
                val c = peek()
                if (c == '*') { i++; v *= power() }
                else if (c == '/') { i++; v /= power() }
                else if (c == '%') { i++; v %= power() }
                else return v
            }
        }

        private fun power(): Double {
            val base = unary()
            if (peek() == '^') {
                i++
                return Math.pow(base, power())
            }
            return base
        }

        private fun unary(): Double {
            val c = peek()
            if (c == '-') { i++; return -unary() }
            if (c == '+') { i++; return unary() }
            return atom()
        }

        private fun atom(): Double {
            if (peek() == '(') {
                i++
                val v = expr()
                if (peek() != ')') throw IllegalArgumentException("missing )")
                i++
                return v
            }
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            if (start == i) throw IllegalArgumentException("number expected")
            return s.substring(start, i).toDouble()
        }
    }
}

data class ContactHit(val name: String, val number: String)

object ContactSearch {

    /** Naam se contacts dhoondho (READ_CONTACTS permission chahiye). Max 4 result. */
    fun find(context: Context, query: String): List<ContactHit> {
        if (query.length < 2) return emptyList()
        return try {
            val out = ArrayList<ContactHit>()
            val seen = HashSet<String>()
            val nameCol = ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
            val cursor = context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(nameCol, ContactsContract.CommonDataKinds.Phone.NUMBER),
                "$nameCol LIKE ?",
                arrayOf("%$query%"),
                "$nameCol ASC"
            )
            cursor?.use { c ->
                while (c.moveToNext() && out.size < 4) {
                    val name = c.getString(0)
                    val num = c.getString(1)
                    if (name != null && num != null) {
                        val id = name + "|" + num.filter { it.isDigit() }
                        if (seen.add(id)) out.add(ContactHit(name, num))
                    }
                }
            }
            out
        } catch (e: Exception) {
            emptyList()
        }
    }
}

object Quick {

    fun dial(context: Context, number: String) {
        try {
            val i = Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number)))
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
        } catch (e: Exception) {
            Toast.makeText(context, "No dialer found", Toast.LENGTH_SHORT).show()
        }
    }

    /** Clipboard ka text (sirf tab padhte hain jab aap row par tap karo). Khaali ho to toast. */
    fun readClipboard(context: Context): String? {
        val text = try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = cm.primaryClip
            if (clip == null || clip.itemCount == 0) null
            else clip.getItemAt(0).coerceToText(context)?.toString()?.trim()
        } catch (e: Exception) {
            null
        }
        if (text.isNullOrEmpty()) {
            Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
            return null
        }
        return text.take(300)
    }

    fun sms(context: Context, number: String) {
        try {
            val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number)))
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
        } catch (e: Exception) {
            Toast.makeText(context, "No messaging app found", Toast.LENGTH_SHORT).show()
        }
    }

    fun whatsApp(context: Context, number: String) {
        try {
            val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + Phone.international(context, number)))
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
        } catch (e: Exception) {
            Toast.makeText(context, "Couldn't open WhatsApp", Toast.LENGTH_SHORT).show()
        }
    }

    fun openUrl(context: Context, text: String) {
        try {
            val url = if (text.startsWith("http", ignoreCase = true)) text else "https://$text"
            val i = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
        } catch (e: Exception) {
            Toast.makeText(context, "No browser found", Toast.LENGTH_SHORT).show()
        }
    }

    fun web(context: Context, query: String) {
        try {
            val i = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.google.com/search?q=" + Uri.encode(query))
            )
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
        } catch (e: Exception) {
            Toast.makeText(context, "No browser found", Toast.LENGTH_SHORT).show()
        }
    }

    fun copy(context: Context, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("result", text))
        Toast.makeText(context, "Copied $text", Toast.LENGTH_SHORT).show()
    }
}

// -------------------------------------------------------------------- fingerprint / screen-lock check

object Biometrics {

    private const val AUTH =
        BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL

    fun available(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(AUTH) == BiometricManager.BIOMETRIC_SUCCESS

    /** Fingerprint ya phone ka PIN/pattern poochho; sahi hone par onOk. */
    fun prompt(activity: FragmentActivity, title: String, onOk: () -> Unit) {
        if (!available(activity)) {
            onOk()
            return
        }
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onOk()
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setAllowedAuthenticators(AUTH)
            .build()
        prompt.authenticate(info)
    }
}

// -------------------------------------------------------------------- backup / restore

object Backup {

    fun toJson(prefs: SharedPreferences): String {
        val data = JSONObject()
        for ((k, v) in prefs.all) {
            val e = JSONObject()
            when (v) {
                is Boolean -> { e.put("t", "b"); e.put("v", v) }
                is Int -> { e.put("t", "i"); e.put("v", v) }
                is Long -> { e.put("t", "l"); e.put("v", v) }
                is Float -> { e.put("t", "f"); e.put("v", v.toDouble()) }
                is String -> { e.put("t", "s"); e.put("v", v) }
                is Set<*> -> {
                    e.put("t", "a")
                    e.put("v", JSONArray(v.map { it.toString() }))
                }
                else -> continue
            }
            data.put(k, e)
        }
        val root = JSONObject()
        root.put("app", "mist")
        root.put("version", 1)
        root.put("prefs", data)
        return root.toString(2)
    }

    /** Backup wapas lagao. Kitni settings aayin wo number lautata hai, galat file ho to -1. */
    fun restore(prefs: SharedPreferences, text: String): Int {
        val root = JSONObject(text)
        if (root.optString("app") != "mist") return -1
        val data = root.getJSONObject("prefs")
        val ed = prefs.edit()
        ed.clear()
        var n = 0
        val keys = data.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val e = data.getJSONObject(k)
            when (e.getString("t")) {
                "b" -> ed.putBoolean(k, e.getBoolean("v"))
                "i" -> ed.putInt(k, e.getInt("v"))
                "l" -> ed.putLong(k, e.getLong("v"))
                "f" -> ed.putFloat(k, e.getDouble("v").toFloat())
                "s" -> ed.putString(k, e.getString("v"))
                "a" -> {
                    val arr = e.getJSONArray("v")
                    val set = HashSet<String>()
                    for (i in 0 until arr.length()) set.add(arr.getString(i))
                    ed.putStringSet(k, set)
                }
                else -> n--
            }
            n++
        }
        ed.commit()
        return n
    }
}

// -------------------------------------------------------------------- smart search rows (numbers, links, units, timer, settings)

data class SmartRow(
    val key: String,
    val title: String,
    val subtitle: String?,
    val primary: (() -> Unit)?,
    val actions: List<Pair<String, () -> Unit>> = emptyList()
)

object SmartSearch {

    private val phoneRe = Regex("^\\+?[0-9][0-9 \\-()]{4,}$")
    private val urlRe = Regex("^(https?://)?([a-z0-9-]+\\.)+[a-z]{2,}(/\\S*)?$", RegexOption.IGNORE_CASE)

    fun rows(context: Context, raw: String, ex: ExtraSettings): List<SmartRow> {
        val q = raw.trim()
        if (q.length < 2) return emptyList()
        val out = ArrayList<SmartRow>()

        if (ex.searchPhone) {
            val digits = q.count { it.isDigit() }
            if (digits in 6..15 && phoneRe.matches(q)) {
                out.add(
                    SmartRow(
                        "x-phone", "Call $q", "Phone number",
                        { Quick.dial(context, q) },
                        listOf(
                            "SMS" to { Quick.sms(context, q) },
                            "WhatsApp" to { Quick.whatsApp(context, q) }
                        )
                    )
                )
            } else if (!q.contains(' ') && urlRe.matches(q)) {
                out.add(SmartRow("x-url", "Open $q", "Website", { Quick.openUrl(context, q) }))
                out.add(SmartRow("x-web", "Save $q as app", "Website", { WebLinks.add(context, q) }))
            }
        }

        if (ex.searchTimer) {
            val r = QuickClock.parse(q)
            if (r != null) {
                out.add(SmartRow("x-clock", r.title, r.subtitle, { r.action(context) }))
            }
        }

        if (ex.searchUnits) {
            val r = QuickUnits.convert(q)
            if (r != null) {
                out.add(SmartRow("x-unit", r.first, r.second, { Quick.copy(context, r.third) }))
            }
        }

        if (ex.searchSettings) {
            for (e in SysSettings.match(q)) {
                out.add(SmartRow("x-set-" + e.label, e.label, "Phone setting", { SysSettings.open(context, e) }))
            }
        }
        return out
    }
}

/** Number ko WhatsApp/SMS ke liye international form mein badalna (SIM ke desh ka code lagakar). */
object Phone {

    private val codes = mapOf(
        "IN" to "91", "US" to "1", "CA" to "1", "GB" to "44", "PK" to "92", "BD" to "880",
        "NP" to "977", "LK" to "94", "AE" to "971", "SA" to "966", "AU" to "61", "DE" to "49",
        "FR" to "33", "ID" to "62", "PH" to "63", "NG" to "234", "ZA" to "27"
    )

    private fun defaultCode(context: Context): String {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        var iso = tm?.simCountryIso.orEmpty()
        if (iso.isBlank()) iso = tm?.networkCountryIso.orEmpty()
        if (iso.isBlank()) iso = Locale.getDefault().country
        return codes[iso.uppercase(Locale.ROOT)] ?: ""
    }

    fun international(context: Context, raw: String): String {
        val t = raw.trim()
        val digits = t.filter { it.isDigit() }
        if (t.startsWith("+")) return digits
        val stripped = digits.trimStart('0')
        if (t.startsWith("00")) return stripped
        val cc = defaultCode(context)
        return if (cc.isNotEmpty() && stripped.length <= 10) cc + stripped else stripped
    }
}

/** "5 km to mi", "70 kg in lb", "30 c to f" - sab offline. */
object QuickUnits {

    private class U(val cat: String, val factor: Double, val label: String)

    private val table: Map<String, U> = HashMap<String, U>().also { m ->
        fun add(cat: String, factor: Double, label: String, vararg names: String) {
            val u = U(cat, factor, label)
            for (n in names) m[n] = u
        }
        add("len", 0.001, "mm", "mm", "millimeter", "millimeters", "millimetre", "millimetres")
        add("len", 0.01, "cm", "cm", "centimeter", "centimeters", "centimetre", "centimetres")
        add("len", 1.0, "m", "m", "meter", "meters", "metre", "metres")
        add("len", 1000.0, "km", "km", "kms", "kilometer", "kilometers", "kilometre", "kilometres")
        add("len", 0.0254, "in", "in", "inch", "inches")
        add("len", 0.3048, "ft", "ft", "foot", "feet")
        add("len", 0.9144, "yd", "yd", "yard", "yards")
        add("len", 1609.344, "mi", "mi", "mile", "miles")
        add("mass", 0.000001, "mg", "mg")
        add("mass", 0.001, "g", "g", "gm", "gram", "grams")
        add("mass", 1.0, "kg", "kg", "kgs", "kilo", "kilos", "kilogram", "kilograms")
        add("mass", 100.0, "quintal", "quintal", "quintals")
        add("mass", 1000.0, "t", "t", "ton", "tons", "tonne", "tonnes")
        add("mass", 0.45359237, "lb", "lb", "lbs", "pound", "pounds")
        add("mass", 0.028349523125, "oz", "oz", "ounce", "ounces")
        add("vol", 0.001, "ml", "ml", "milliliter", "milliliters", "millilitre", "millilitres")
        add("vol", 1.0, "l", "l", "lt", "liter", "liters", "litre", "litres")
        add("vol", 3.785411784, "gal", "gal", "gallon", "gallons")
        add("spd", 1.0 / 3.6, "km/h", "kmh", "kph", "km/h", "kmph")
        add("spd", 0.44704, "mph", "mph")
        add("spd", 1.0, "m/s", "m/s", "mps")
        add("time", 1.0, "sec", "s", "sec", "secs", "second", "seconds")
        add("time", 60.0, "min", "min", "mins", "minute", "minutes")
        add("time", 3600.0, "hr", "h", "hr", "hrs", "hour", "hours")
        add("time", 86400.0, "day", "d", "day", "days")
        add("temp", 1.0, "\u00B0C", "c", "\u00B0c", "celsius")
        add("temp", 1.0, "\u00B0F", "f", "\u00B0f", "fahrenheit")
        add("temp", 1.0, "K", "k", "kelvin")
    }

    private val re = Regex(
        "^(-?[0-9][0-9,]*(?:\\.[0-9]+)?)\\s*([a-zA-Z\u00B0/]+)\\s+(?:to|in|into|=|->)\\s+([a-zA-Z\u00B0/]+)$"
    )

    /** (title, subtitle, copy text) ya null. */
    fun convert(raw: String): Triple<String, String, String>? {
        val m = re.find(raw.trim()) ?: return null
        val value = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null
        val from = table[m.groupValues[2].lowercase(Locale.ROOT)] ?: return null
        val to = table[m.groupValues[3].lowercase(Locale.ROOT)] ?: return null
        if (from.cat != to.cat) return null
        val result = if (from.cat == "temp") {
            val c = when (from.label) {
                "\u00B0F" -> (value - 32.0) * 5.0 / 9.0
                "K" -> value - 273.15
                else -> value
            }
            when (to.label) {
                "\u00B0F" -> c * 9.0 / 5.0 + 32.0
                "K" -> c + 273.15
                else -> c
            }
        } else {
            value * from.factor / to.factor
        }
        if (result.isNaN() || result.isInfinite()) return null
        val shown = num(result) + " " + to.label
        return Triple("= $shown", num(value) + " " + from.label + " \u2192 " + to.label + " \u00B7 tap to copy", shown)
    }

    private fun num(v: Double): String {
        var s = String.format(Locale.US, "%.4f", v).trimEnd('0').trimEnd('.')
        if (s == "-0") s = "0"
        return s
    }
}

/** "timer 10", "timer 1h 30m", "alarm 6:30 am" - phone ke Clock app mein set hota hai. */
object QuickClock {

    class ClockResult(val title: String, val subtitle: String, val action: (Context) -> Unit)

    private val head = Regex("^(timer|alarm)\\s+(.+)$", RegexOption.IGNORE_CASE)
    private val part = Regex("(\\d+(?:\\.\\d+)?)\\s*(hours?|hrs?|h|minutes?|mins?|m|seconds?|secs?|s)?", RegexOption.IGNORE_CASE)
    private val clock = Regex("^(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?$", RegexOption.IGNORE_CASE)

    fun parse(raw: String): ClockResult? {
        val m = head.find(raw.trim()) ?: return null
        val rest = m.groupValues[2].trim()
        return if (m.groupValues[1].lowercase(Locale.ROOT) == "timer") timer(rest) else alarm(rest)
    }

    private fun timer(rest: String): ClockResult? {
        if (part.replace(rest, "").isNotBlank()) return null
        var total = 0.0
        var found = false
        for (p in part.findAll(rest)) {
            val n = p.groupValues[1].toDoubleOrNull() ?: return null
            val unit = p.groupValues[2].lowercase(Locale.ROOT)
            total += when {
                unit.startsWith("h") -> n * 3600.0
                unit.startsWith("s") -> n
                else -> n * 60.0
            }
            found = true
        }
        val secs = total.toInt()
        if (!found || secs < 1 || secs > 86_400) return null
        val label = durationLabel(secs)
        return ClockResult("Set timer for $label", "Starts in your Clock app") { context ->
            val i = Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH, secs)
                .putExtra(AlarmClock.EXTRA_MESSAGE, "Mist timer")
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            fire(context, i, "Timer set for $label")
        }
    }

    private fun alarm(rest: String): ClockResult? {
        val m = clock.find(rest) ?: return null
        val h = m.groupValues[1].toInt()
        val min = m.groupValues[2].ifEmpty { "0" }.toInt()
        val ap = m.groupValues[3].lowercase(Locale.ROOT)
        if (min !in 0..59) return null
        val hour24: Int = when {
            ap.isNotEmpty() -> {
                if (h !in 1..12) return null
                (h % 12) + (if (ap == "pm") 12 else 0)
            }
            h in 13..23 || h == 0 -> h
            h in 1..12 -> {
                // am/pm nahi likha: jo samay pehle aaye wahi.
                val c = Calendar.getInstance()
                val now = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
                val am = h % 12
                val pm = am + 12
                val dAm = ((am * 60 + min) - now + 1440) % 1440
                val dPm = ((pm * 60 + min) - now + 1440) % 1440
                if (dAm <= dPm) am else pm
            }
            else -> return null
        }
        val label = fmtTime(hour24 * 60 + min)
        return ClockResult("Set alarm for $label", "Rings in your Clock app") { context ->
            val i = Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, hour24)
                .putExtra(AlarmClock.EXTRA_MINUTES, min)
                .putExtra(AlarmClock.EXTRA_MESSAGE, "Mist alarm")
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            fire(context, i, "Alarm set for $label")
        }
    }

    private fun durationLabel(sec: Int): String {
        val h = sec / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        return listOfNotNull(
            if (h > 0) "$h h" else null,
            if (m > 0) "$m min" else null,
            if (s > 0) "$s s" else null
        ).joinToString(" ")
    }

    private fun fire(context: Context, intent: Intent, done: String) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            Toast.makeText(context, done, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Couldn't set it. Try the Clock app.", Toast.LENGTH_SHORT).show()
        }
    }
}

/** "wifi", "battery", "storage" likho aur seedha phone ki wahi setting khul jaaye. */
object SysSettings {

    class Entry(val label: String, val action: String, val keys: List<String>)

    private val entries = listOf(
        Entry("Wi-Fi settings", "android.settings.WIFI_SETTINGS", listOf("wifi", "wi-fi", "wlan", "internet")),
        Entry("Bluetooth settings", "android.settings.BLUETOOTH_SETTINGS", listOf("bluetooth")),
        Entry("Airplane mode", "android.settings.AIRPLANE_MODE_SETTINGS", listOf("airplane", "aeroplane", "flight")),
        Entry("Mobile data usage", "android.settings.DATA_USAGE_SETTINGS", listOf("mobile data", "data usage", "data")),
        Entry("Display & brightness", "android.settings.DISPLAY_SETTINGS", listOf("display", "brightness", "screen", "dark mode", "font size")),
        Entry("Sound & volume", "android.settings.SOUND_SETTINGS", listOf("sound", "volume", "ringtone", "vibration")),
        Entry("Battery saver", "android.settings.BATTERY_SAVER_SETTINGS", listOf("battery", "power saving", "saver")),
        Entry("Storage", "android.settings.INTERNAL_STORAGE_SETTINGS", listOf("storage", "space", "memory")),
        Entry("Location", "android.settings.LOCATION_SOURCE_SETTINGS", listOf("location", "gps")),
        Entry("Date & time", "android.settings.DATE_SETTINGS", listOf("date", "time", "timezone")),
        Entry("Language", "android.settings.LOCALE_SETTINGS", listOf("language", "locale")),
        Entry("Accessibility", "android.settings.ACCESSIBILITY_SETTINGS", listOf("accessibility", "talkback")),
        Entry("Apps", "android.settings.MANAGE_APPLICATIONS_SETTINGS", listOf("app manager", "permissions")),
        Entry("Default apps", "android.settings.MANAGE_DEFAULT_APPS_SETTINGS", listOf("default apps", "default launcher", "home app")),
        Entry("NFC", "android.settings.NFC_SETTINGS", listOf("nfc")),
        Entry("Security & lock screen", "android.settings.SECURITY_SETTINGS", listOf("security", "lock screen", "fingerprint", "password")),
        Entry("Privacy", "android.settings.PRIVACY_SETTINGS", listOf("privacy")),
        Entry("Cast", "android.settings.CAST_SETTINGS", listOf("cast", "screen mirroring")),
        Entry("Developer options", "android.settings.APPLICATION_DEVELOPMENT_SETTINGS", listOf("developer", "usb debugging")),
        Entry("About phone", "android.settings.DEVICE_INFO_SETTINGS", listOf("about phone", "phone info", "android version")),
        Entry("Phone settings", "android.settings.SETTINGS", listOf("settings"))
    )

    fun match(raw: String): List<Entry> {
        val q = raw.trim().lowercase(Locale.ROOT)
        if (q.length < 3) return emptyList()
        return entries.filter { e ->
            e.keys.any { k -> k.startsWith(q) || (q.length >= 4 && k.contains(q)) }
        }.take(3)
    }

    fun open(context: Context, e: Entry) {
        try {
            val i = Intent(e.action)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
        } catch (ex: Exception) {
            try {
                val i = Intent("android.settings.SETTINGS")
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(i)
            } catch (ex2: Exception) {
                Toast.makeText(context, "Couldn't open that setting", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

// -------------------------------------------------------------------- website apps
const val WEB_PKG = "mist.web"

/** Website ko app ki tarah rakhta hai: drawer, canvas, pin aur folder sab mein. */
object WebLinks {
    var version by mutableIntStateOf(0)
        private set

    private fun prefs(c: Context) = c.getSharedPreferences("mist_web", Context.MODE_PRIVATE)
    private fun urls(c: Context): Set<String> = prefs(c).getStringSet("urls", emptySet()).orEmpty()

    private fun save(c: Context, set: Set<String>) {
        prefs(c).edit().putStringSet("urls", set).apply()
        version++
    }

    fun add(c: Context, text: String) {
        val url = if (text.startsWith("http", true)) text else "https://$text"
        save(c, urls(c) + url)
        Toast.makeText(c, "Website add ho gayi", Toast.LENGTH_SHORT).show()
    }

    fun remove(c: Context, url: String) = save(c, urls(c) - url)

    fun entries(c: Context): List<AppEntry> = urls(c).map { url ->
        val name = (Uri.parse(url).host ?: url).removePrefix("www.").removePrefix("m.")
            .substringBefore('.').replaceFirstChar { it.uppercase() }
        AppEntry(name, WEB_PKG, url, letterIcon(name))
    }

    private fun letterIcon(name: String): ImageBitmap {
        val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        p.color = 0xFF3B4A6B.toInt()
        canvas.drawCircle(64f, 64f, 64f, p)
        p.color = -1
        p.textSize = 64f
        p.textAlign = android.graphics.Paint.Align.CENTER
        canvas.drawText(name.take(1).uppercase(), 64f, 86f, p)
        return bmp.asImageBitmap()
    }
}
