package com.mist.launcher

import android.Manifest
import android.app.ActivityManager
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.provider.CalendarContract
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Widgets ka data: battery, RAM, network, weather, music, calendar, steps, timer.
 * Yahan Compose nahi hai, sirf Android ke seedhe APIs aur chhota hisaab (isliye alag se test ho jata hai).
 */

// ------------------------------------------------------------------ models

data class BatteryInfo(val level: Int, val charging: Boolean, val tempC: Float)

data class MemInfo(val usedGb: Float, val totalGb: Float)

data class EventItem(val title: String, val begin: Long, val end: Long, val allDay: Boolean)

class MediaInfo(
    val title: String,
    val artist: String,
    val art: Bitmap?,
    val playing: Boolean,
    val posMs: Long,
    val durMs: Long,
    val controller: MediaController
)

enum class WeatherKind { SUN, PARTLY, CLOUD, FOG, RAIN, SNOW, STORM }

data class WeatherNow(val city: String, val temp: Float, val code: Int, val at: Long)

class WidgetSlot(val id: String, val w: Float, val h: Float)

data class StepState(val day: Int, val base: Long, val last: Long, val carry: Long)

class CheckItem(val text: String, val done: Boolean)

// ------------------------------------------------------------------ pure helpers (test ho jaate hain)

object WidgetMath {

    /** Mbps: (pichhli aur ab ki bytes, beech ka waqt ms). Galat / ulte sample par 0. */
    fun speedMbps(prevBytes: Long, nowBytes: Long, dtMs: Long): Float {
        if (prevBytes < 0L || nowBytes < prevBytes || dtMs <= 0L) return 0f
        return (nowBytes - prevBytes) * 8f / 1_000_000f / (dtMs / 1000f)
    }

    /** History mein nayi value jodo, sirf aakhri `max` rakho. */
    fun push(history: List<Float>, v: Float, max: Int): List<Float> {
        val next = history + v
        return if (next.size > max) next.subList(next.size - max, next.size) else next
    }

    /** Timer mein kitna waqt bacha (ms). */
    fun focusRemaining(running: Boolean, endAt: Long, leftMs: Long, now: Long): Long =
        if (running) (endAt - now).coerceAtLeast(0L) else leftMs

    /** "MM:SS" (adhoore second ko upar le jaate hain taaki 25:00 se shuru ho). */
    fun mmss(ms: Long): String {
        val total = (ms.coerceAtLeast(0L) + 999L) / 1000L
        val m = total / 60L
        val s = total % 60L
        return (if (m < 10) "0" else "") + m + ":" + (if (s < 10) "0" else "") + s
    }

    /** Step counter phone chalu hone se ginta hai; aaj ke steps nikalne ka hisaab (reboot ho to bhi). */
    fun stepUpdate(old: StepState?, counter: Long, day: Int): StepState {
        if (old == null || old.day != day) return StepState(day, counter, counter, 0L)
        if (counter < old.last) return StepState(day, 0L, counter, old.carry + (old.last - old.base))
        return old.copy(last = counter)
    }

    fun stepsToday(s: StepState): Long = s.carry + (s.last - s.base)

    fun stepsEncode(s: StepState): String = "${s.day},${s.base},${s.last},${s.carry}"

    fun stepsDecode(text: String): StepState? {
        val p = text.split(",")
        if (p.size != 4) return null
        val day = p[0].toIntOrNull() ?: return null
        val base = p[1].toLongOrNull() ?: return null
        val last = p[2].toLongOrNull() ?: return null
        val carry = p[3].toLongOrNull() ?: return null
        return StepState(day, base, last, carry)
    }

    fun dayKey(cal: Calendar): Int = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)

    /** Default jagah: widgets ko ek ke baad ek ("shelf") bina overlap ke bithao. */
    fun packSlots(
        slots: List<WidgetSlot>,
        screenW: Float,
        left: Float,
        top: Float,
        gap: Float
    ): Map<String, Pair<Float, Float>> {
        val out = LinkedHashMap<String, Pair<Float, Float>>()
        var x = left
        var y = top
        var rowH = 0f
        for (s in slots) {
            if (x > left && x + s.w > screenW - left) {
                x = left
                y += rowH + gap
                rowH = 0f
            }
            out[s.id] = x to y
            x += s.w + gap
            if (s.h > rowH) rowH = s.h
        }
        return out
    }

    /** Checklist: har line "1<TAB>text" (1 = ho gaya). Text mein tab / newline nahi rehte. */
    fun checkEncode(items: List<CheckItem>): String =
        items.joinToString("\n") { (if (it.done) "1" else "0") + "\t" + it.text.replace('\t', ' ').replace('\n', ' ') }

    fun checkDecode(text: String): List<CheckItem> {
        val out = ArrayList<CheckItem>()
        for (line in text.split("\n")) {
            val i = line.indexOf('\t')
            if (i < 0) continue
            val t = line.substring(i + 1).trim()
            if (t.isNotEmpty()) out.add(CheckItem(t, line.substring(0, i) == "1"))
        }
        return out
    }

    /** WMO weather code -> kis tarah ka icon. */
    fun weatherKind(code: Int): WeatherKind = when (code) {
        0, 1 -> WeatherKind.SUN
        2 -> WeatherKind.PARTLY
        3 -> WeatherKind.CLOUD
        45, 48 -> WeatherKind.FOG
        in 51..67, in 80..82 -> WeatherKind.RAIN
        in 71..77, 85, 86 -> WeatherKind.SNOW
        in 95..99 -> WeatherKind.STORM
        else -> WeatherKind.CLOUD
    }

    fun weatherText(code: Int): String = when (code) {
        0 -> "Clear"
        1 -> "Mostly clear"
        2 -> "Partly cloudy"
        3 -> "Cloudy"
        45, 48 -> "Fog"
        in 51..57 -> "Drizzle"
        in 61..67 -> "Rain"
        in 71..77, 85, 86 -> "Snow"
        in 80..82 -> "Showers"
        in 95..99 -> "Thunderstorm"
        else -> "Cloudy"
    }
}

// ------------------------------------------------------------------ Android se data

object WidgetData {

    fun battery(ctx: Context): BatteryInfo {
        val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return BatteryInfo(0, false, 0f)
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val pct = if (level >= 0 && scale > 0) level * 100 / scale else 0
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
        return BatteryInfo(pct, charging, temp)
    }

    fun memory(ctx: Context): MemInfo {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        val gb = 1024f * 1024f * 1024f
        return MemInfo((mi.totalMem - mi.availMem) / gb, mi.totalMem / gb)
    }

    /** Phone ki storage kitni bhari hai (0..100). */
    fun storageUsedPct(): Int {
        return try {
            val st = StatFs(Environment.getDataDirectory().path)
            val total = st.blockCountLong * st.blockSizeLong
            val free = st.availableBlocksLong * st.blockSizeLong
            if (total <= 0L) 0 else ((total - free) * 100L / total).toInt()
        } catch (e: Exception) {
            0
        }
    }

    /** Ab tak ki total download / upload bytes (-1 = phone nahi batata). */
    fun rxBytes(): Long = TrafficStats.getTotalRxBytes()

    fun txBytes(): Long = TrafficStats.getTotalTxBytes()

    // ---------------------------------------------------------------- weather (Open-Meteo, bina key ke)

    /** City ka naam -> abhi ka mausam. Internet nahi / city nahi mili to null. */
    suspend fun fetchWeather(city: String, fahrenheit: Boolean): WeatherNow? = withContext(Dispatchers.IO) {
        try {
            val geoBody = httpGet(
                "https://geocoding-api.open-meteo.com/v1/search?name=" +
                    URLEncoder.encode(city.trim(), "UTF-8") + "&count=1&language=en&format=json"
            ) ?: return@withContext null
            val results = JSONObject(geoBody).optJSONArray("results") ?: return@withContext null
            if (results.length() == 0) return@withContext null
            val place = results.getJSONObject(0)
            val lat = place.getDouble("latitude")
            val lon = place.getDouble("longitude")
            val name = place.optString("name", city.trim())
            val unit = if (fahrenheit) "&temperature_unit=fahrenheit" else ""
            val body = httpGet(
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current_weather=true$unit"
            ) ?: return@withContext null
            val now = JSONObject(body).getJSONObject("current_weather")
            WeatherNow(name, now.getDouble("temperature").toFloat(), now.getInt("weathercode"), System.currentTimeMillis())
        } catch (e: Exception) {
            null
        }
    }

    private fun httpGet(url: String): String? {
        val conn = URL(url).openConnection() as HttpURLConnection
        return try {
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.requestMethod = "GET"
            if (conn.responseCode == 200) conn.inputStream.bufferedReader().use { it.readText() } else null
        } finally {
            conn.disconnect()
        }
    }

    // ---------------------------------------------------------------- music (MediaSession, notification access se)

    fun hasMediaAccess(ctx: Context): Boolean = NotifActions.hasAccess(ctx)

    /** Abhi jo chal raha hai (chal nahi raha to jo pehla session hai). Access nahi / kuch nahi to null. */
    fun readMedia(ctx: Context): MediaInfo? {
        return try {
            val msm = ctx.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val sessions = msm.getActiveSessions(ComponentName(ctx, MistNotificationService::class.java))
            if (sessions.isEmpty()) return null
            val c = sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: sessions[0]
            val md = c.metadata
            val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
            val artist = (md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)).orEmpty()
            val art = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            val dur = md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
            val ps = c.playbackState
            val playing = ps?.state == PlaybackState.STATE_PLAYING
            var pos = ps?.position ?: 0L
            if (ps != null && playing) {
                val sinceUpdate = SystemClock.elapsedRealtime() - ps.lastPositionUpdateTime
                pos += (sinceUpdate * ps.playbackSpeed).toLong()
            }
            if (title.isEmpty() && artist.isEmpty()) null
            else MediaInfo(title, artist, art, playing, pos.coerceAtLeast(0L), dur.coerceAtLeast(0L), c)
        } catch (e: Exception) {
            null
        }
    }

    // ---------------------------------------------------------------- calendar

    fun hasCalendar(ctx: Context): Boolean =
        ctx.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** Agle 2 din ke events (jo ho chuke hain wo nahi), shuru ke hisaab se. */
    fun readEvents(ctx: Context, max: Int): List<EventItem> {
        if (!hasCalendar(ctx)) return emptyList()
        val out = ArrayList<EventItem>()
        try {
            val now = System.currentTimeMillis()
            val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(uri, now)
            ContentUris.appendId(uri, now + 2L * 24L * 60L * 60L * 1000L)
            val cursor = ctx.contentResolver.query(
                uri.build(),
                arrayOf(
                    CalendarContract.Instances.TITLE,
                    CalendarContract.Instances.BEGIN,
                    CalendarContract.Instances.END,
                    CalendarContract.Instances.ALL_DAY
                ),
                null,
                null,
                CalendarContract.Instances.BEGIN + " ASC"
            )
            cursor?.use {
                while (it.moveToNext() && out.size < max) {
                    val title = it.getString(0).orEmpty().ifBlank { "(No title)" }
                    out.add(EventItem(title, it.getLong(1), it.getLong(2), it.getInt(3) == 1))
                }
            }
        } catch (e: Exception) {
            // permission wapas li gayi ya provider nahi: khali list
        }
        return out
    }

    // ---------------------------------------------------------------- steps

    fun hasStepPermission(ctx: Context): Boolean =
        android.os.Build.VERSION.SDK_INT < 29 ||
            ctx.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
}
