package com.mist.launcher

import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Telephony
import android.telecom.TelecomManager
import android.widget.Toast
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.util.Random
import kotlin.concurrent.thread

/** Screen ka naap dp mein (widgets ko sahi jagah rakhne ke liye). */
class ScreenDp(val w: Float, val h: Float, val top: Float, val bottom: Float)

/**
 * Default setup "Midnight Glass": ek tap mein poora look, theme ki tarah.
 * Settings seedhe prefs mein likhi jaati hain, phir activity dobara banti hai aur sab naya padh leti hai.
 * Lagane se pehle purani values "mist_preset_undo" mein rakh li jaati hain (Undo ke liye).
 */
object MidnightGlass {

    const val NAME = "Midnight Glass"

    private const val DOCK = "Dock"
    private const val LAUNCHER_PREFS = "mist_launcher"
    private const val UNDO_PREFS = "mist_preset_undo"

    private fun main(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(LAUNCHER_PREFS, Context.MODE_PRIVATE)

    private fun backup(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(UNDO_PREFS, Context.MODE_PRIVATE)

    fun canUndo(context: Context): Boolean = backup(context).getBoolean("saved", false)

    /** Preset ki saari values. Keys wahi hain jo LauncherState / Widgets / Switches padhte hain. */
    private fun settings(screen: ScreenDp): Map<String, Any> {
        val s = LinkedHashMap<String, Any>()

        // Theme, icons, font
        s["theme"] = Themes.indexOfFirst { it.name == "OLED" }.coerceAtLeast(0)
        s["x_auto_theme"] = false
        s["icon_look"] = LOOK_MONO
        s["drawer_look"] = LOOK_MONO
        s["font_index"] = 0 // Inter

        // Home screen
        s["clock_style"] = LauncherState.CLOCK_TYPO
        s["clock_x"] = -1f
        s["clock_y"] = -1f
        s["app_pos"] = ""
        s["dim_level"] = 0
        s["text_size"] = 1
        s["home_style"] = LauncherState.HOME_ICON_SIDE
        s["home_align"] = LauncherState.HOME_ALIGN_LEFT
        s["swipe_down_search"] = true
        s["icon_scale"] = 0.9f
        s["text_scale"] = 0.9f
        s["sw_clock"] = true
        s["sw_apps"] = true
        s["sw_down"] = true
        s["sw_shade"] = false // wallpaper pehle se kala hai
        s["rail_home"] = false // upar-right ke weather se takrata hai

        // App drawer
        s["drawer_style"] = 0 // Icon + name
        s["rail_drawer"] = true
        s["drawer_icon_scale"] = 0.95f
        s["drawer_text_scale"] = 0.95f

        // Dock = ek folder tile
        s["tiles_on"] = true
        s["tile_top"] = false
        s["tile_count"] = 1
        s["tile_cols"] = 4
        s["tile_shape"] = LauncherState.TILE_PILL
        s["tile_scale"] = 1f
        s["tile_glass"] = 1 // Soft
        s["tile_border"] = true
        s["tile_title"] = false
        s["tile_names"] = false

        // Widgets: sirf weather (upar right) aur battery ring (Dock ke upar)
        s["w_master"] = true
        WidgetDefs.forEach { s["w_${it.id}_on"] = it.id == "weather" || it.id == "ring" }

        val weatherScale = 0.7f
        s["w_weather_look"] = 1 // Mono
        s["w_weather_accent"] = 6 // White
        s["w_weather_scale"] = weatherScale
        s["w_weather_x"] = (screen.w - 156f * weatherScale - 10f).coerceAtLeast(0f)
        s["w_weather_y"] = screen.top + 4f

        s["w_ring_look"] = 1 // Mono
        s["w_ring_accent"] = 2 // Amber
        s["w_ring_scale"] = 1f
        s["w_ring_x"] = (screen.w - 84f - 24f).coerceAtLeast(0f)
        // 28 = tile ke neeche ki jagah, 62 = tile, 14 = gap, 84 = ring
        s["w_ring_y"] = (screen.h - screen.bottom - 28f - 62f - 14f - 84f).coerceAtLeast(0f)

        return s
    }

    /** Preset lagao. Toast ke liye message lautata hai. */
    fun apply(context: Context, state: LauncherState, screen: ScreenDp): String {
        val prefs = main(context)
        val undoPrefs = backup(context)
        val values = settings(screen)
        val first = !undoPrefs.getBoolean("saved", false)
        val save = undoPrefs.edit()

        // Purani values sirf pehli baar rakho, warna dobara lagane par preset hi "purana" ban jaata.
        if (first) {
            val old = prefs.all
            values.keys.forEach { key -> save.putAny("v:$key", old[key]) }
            save.putStringSet("keys", values.keys.toSet())
            save.putBoolean("zen_bare", Zen.widgetBare)
            save.putBoolean("zen_compact", Zen.compactFolders)
            save.putInt("zen_label", Zen.labelMode)
            save.putBoolean("saved", true)
        }

        val edit = prefs.edit()
        values.forEach { (key, value) -> edit.putAny(key, value) }

        // ---- Dock folder sabse pehle, taaki wahi tile bane ----
        val folders = state.folders
        val found = folders.indexOfFirst { it.name.equals(DOCK, ignoreCase = true) }
        val keys = dockKeys(context, state)
        var note = ""
        if (found >= 0) {
            val old = folders[found]
            val fill = state.folderApps(old).isEmpty() && keys.isNotEmpty()
            val dock = if (fill) old.copy(keys = keys) else old
            edit.putString("folders", foldersJson(listOf(dock) + folders.filterIndexed { i, _ -> i != found }))
            if (first) {
                save.putString("dock_id", old.id)
                save.putInt("dock_index", found)
                if (fill) save.putString("dock_keys", JSONArray(old.keys).toString())
            }
        } else if (keys.isNotEmpty() && folders.size < LauncherState.MAX_FOLDERS) {
            val dock = Folder("preset-${System.currentTimeMillis()}", DOCK, keys)
            edit.putString("folders", foldersJson(listOf(dock) + folders))
            val created = undoPrefs.getStringSet("created", emptySet()).orEmpty()
            save.putStringSet("created", created + dock.id)
        } else {
            note = if (keys.isEmpty()) " (Dock not made: apps not found)" else " (Dock not made: folders are full)"
        }

        save.commit()
        edit.commit()

        Zen.updateWidgetBare(true)
        Zen.updateCompact(false)
        Zen.updateLabelMode(0)

        return "$NAME applied$note"
    }

    /** Preset se pehle wali settings wapas (wallpaper nahi). */
    fun undo(context: Context, state: LauncherState) {
        val undoPrefs = backup(context)
        if (!undoPrefs.getBoolean("saved", false)) return
        val old = undoPrefs.all
        val edit = main(context).edit()
        undoPrefs.getStringSet("keys", emptySet()).orEmpty().forEach { key -> edit.putAny(key, old["v:$key"]) }

        // Folders: sirf preset ka kiya hua badlav hatao, baad mein banaye folders rehne do.
        val created = undoPrefs.getStringSet("created", emptySet()).orEmpty()
        var folders = state.folders.filterNot { it.id in created }
        val dockId = undoPrefs.getString("dock_id", null)
        val at = folders.indexOfFirst { it.id == dockId }
        if (at >= 0) {
            var dock = folders[at]
            val oldKeys = undoPrefs.getString("dock_keys", null)
            if (oldKeys != null) {
                val array = JSONArray(oldKeys)
                dock = dock.copy(keys = List(array.length()) { array.getString(it) })
            }
            val rest = folders.filterIndexed { i, _ -> i != at }
            val to = undoPrefs.getInt("dock_index", 0).coerceIn(0, rest.size)
            folders = rest.take(to) + dock + rest.drop(to)
        }
        edit.putString("folders", foldersJson(folders))
        edit.commit()

        Zen.updateWidgetBare(undoPrefs.getBoolean("zen_bare", true))
        Zen.updateCompact(undoPrefs.getBoolean("zen_compact", false))
        Zen.updateLabelMode(undoPrefs.getInt("zen_label", 0))

        undoPrefs.edit().clear().commit()
    }

    /** null = key pehle thi hi nahi, isliye hata do. */
    private fun SharedPreferences.Editor.putAny(key: String, value: Any?) {
        when (value) {
            null -> remove(key)
            is Boolean -> putBoolean(key, value)
            is Int -> putInt(key, value)
            is Long -> putLong(key, value)
            is Float -> putFloat(key, value)
            is String -> putString(key, value)
            is Set<*> -> putStringSet(key, value.map { it.toString() }.toSet())
        }
    }

    private fun foldersJson(list: List<Folder>): String {
        val array = JSONArray()
        list.forEach { folder ->
            array.put(
                JSONObject()
                    .put("id", folder.id)
                    .put("name", folder.name)
                    .put("keys", JSONArray(folder.keys))
            )
        }
        return array.toString()
    }

    /** Phone, Messages, Camera, Browser: phone ke default apps. */
    private fun dockKeys(context: Context, state: LauncherState): List<String> {
        val pm = context.packageManager
        val visible = state.apps.filter { it.key !in state.hiddenKeys }

        fun pick(intent: Intent, preferred: String?): String? {
            val found = runCatching { pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY) }
                .getOrDefault(emptyList())
            val byDefault = runCatching {
                pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
            }.getOrNull()
            val system = found
                .filter { ((it.activityInfo.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM) != 0 }
                .map { it.activityInfo.packageName }
            val order = listOfNotNull(preferred, byDefault) + system + found.map { it.activityInfo.packageName }
            return order.firstNotNullOfOrNull { pkg -> visible.firstOrNull { it.packageName == pkg }?.key }
        }

        val dialer = runCatching {
            (context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager).defaultDialerPackage
        }.getOrNull()
        val sms = runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()

        return listOfNotNull(
            pick(Intent(Intent.ACTION_DIAL), dialer),
            pick(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")), sms),
            pick(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), null),
            pick(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE), null)
        ).distinct()
    }

    // ---------------------------------------------------------------- wallpaper

    /** Wallpaper yahin bana kar sirf home screen par lagata hai (lock screen nahi badalta). */
    fun setWallpaper(context: Context, width: Int, height: Int) {
        val app = context.applicationContext
        thread {
            val ok = runCatching {
                val bitmap = drawWallpaper(width, height)
                WallpaperManager.getInstance(app).setBitmap(bitmap, null, true, WallpaperManager.FLAG_SYSTEM)
            }.map { it != 0 }.getOrDefault(false)
            if (!ok) {
                Handler(Looper.getMainLooper()).post {
                    Toast.makeText(app, "Couldn't set the wallpaper", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    /** Pure black, neeche-left halki grey roshni, ek patli warm beige line aur halka film grain. */
    private fun drawWallpaper(w: Int, h: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(0xFF000000.toInt())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        paint.shader = RadialGradient(
            0f, h.toFloat(), w * 1.15f,
            intArrayOf(0x2EA0A2A8, 0x12A0A2A8, 0x00A0A2A8),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)

        val y = h * 0.7f
        val thick = (w / 540f).coerceAtLeast(1.5f)
        paint.color = 0xFF000000.toInt()
        paint.shader = LinearGradient(
            w * 0.08f, y, w * 0.92f, y,
            intArrayOf(0x00D8C8B0, 0xB3D8C8B0.toInt(), 0x00D8C8B0),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(w * 0.08f, y, w * 0.92f, y + thick, paint)

        paint.shader = null
        val random = Random(7L)
        repeat(w * h / 70) {
            paint.color = ((6 + random.nextInt(12)) shl 24) or 0x00FFFFFF
            canvas.drawPoint(random.nextFloat() * w, random.nextFloat() * h, paint)
        }
        return bitmap
    }
}

/** Settings ke sabse upar: DEFAULT SETUP card. */
@Composable
internal fun PresetCard(state: LauncherState) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val top = WindowInsets.statusBars.getTop(density) / density.density
    val bottom = WindowInsets.navigationBars.getBottom(density) / density.density
    var wallpaper by remember { mutableStateOf(true) }

    GroupLabel("DEFAULT SETUP")
    GroupCard {
        NavRow(
            title = MidnightGlass.NAME,
            subtitle = "Tap to apply the whole look",
            onClick = {
                val metrics = context.resources.displayMetrics
                val width = view.rootView.width.takeIf { it > 0 } ?: metrics.widthPixels
                val height = view.rootView.height.takeIf { it > 0 } ?: metrics.heightPixels
                val screen = ScreenDp(width / density.density, height / density.density, top, bottom)
                val message = MidnightGlass.apply(context, state, screen)
                if (wallpaper) MidnightGlass.setWallpaper(context, width, height)
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                context.findActivity()?.recreate()
            }
        ) { tint -> SGlyphIcon(SGlyph.PALETTE, tint, Modifier.size(20.dp)) }
        RowDivider()
        ToggleRow(
            title = "Also set wallpaper",
            subtitle = "Old wallpaper can't be undone",
            checked = wallpaper,
            onChange = { wallpaper = it }
        ) { tint -> GlyphIcon(Glyph.STAR, tint, Modifier.size(20.dp)) }
        if (MidnightGlass.canUndo(context)) {
            RowDivider()
            NavRow(
                title = "Undo",
                subtitle = "Bring back your old settings",
                onClick = {
                    MidnightGlass.undo(context, state)
                    context.findActivity()?.recreate()
                }
            ) { tint -> SGlyphIcon(SGlyph.BACK, tint, Modifier.size(20.dp)) }
        }
    }
}
