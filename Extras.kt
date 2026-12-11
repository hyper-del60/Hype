package com.mist.launcher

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
import android.provider.ContactsContract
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
        adminActive = isAdmin()
        contactsGranted = hasContactsPermission()
        if (!contactsGranted && searchContacts) updateSearchContacts(false)
    }

    private companion object {
        const val K_MATH = "x_search_math"
        const val K_WEB = "x_search_web"
        const val K_CONTACTS = "x_search_contacts"
        const val K_SHORTCUTS = "x_shortcuts"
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
