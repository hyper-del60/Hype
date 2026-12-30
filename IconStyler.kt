package com.mist.launcher

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build

// 11 icon looks (Mist Launcher icon looks & styles).
const val LOOK_ORIGINAL = 0
const val LOOK_MONO = 1
const val LOOK_BADGE = 2
const val LOOK_TINT = 3
const val LOOK_TEXT = 4
const val LOOK_TILE = 5   // dark glossy tile + rangeen glyph
const val LOOK_SLATE = 6  // dark graphite tile + grey glyph
const val LOOK_CLAY = 7      // 3D soft-clay squircles
const val LOOK_GRADIENT = 8  // modern gradient squircles
const val LOOK_GLASS = 9     // dark glass tiles + rangeen glyph
const val LOOK_HYPER = 10    // HyperOS jaisa: kaala squircle tile, patla bevel, bada rangeen glyph
const val LOOK_COUNT = 11

val IconLookNames = listOf(
    "Original", "Monochrome", "Monogram", "Duotone", "Text only", "Dark tile", "Grey tile",
    "3D Clay", "Gradient", "Dark glass", "Hyper dark"
)

/**
 * Monochrome (wireframe outline) aur Duotone (icy blue) icons bitmap se banate hain.
 * Original, Monogram aur Text only ko bitmap nahi chahiye.
 */
object IconStyler {

    internal const val SIZE = 96
    private const val BIG = SIZE * 3 / 2

    // Duotone: dark steel blue se icy light blue tak.
    private const val DARK_R = 36
    private const val DARK_G = 66
    private const val DARK_B = 128
    private const val LIGHT_R = 196
    private const val LIGHT_G = 224
    private const val LIGHT_B = 255

    fun build(context: Context, packageName: String, activityName: String, look: Int, label: String = ""): Bitmap? =
        runCatching {
            val drawable = context.packageManager.getActivityIcon(ComponentName(packageName, activityName))
            when (look) {
                LOOK_MONO -> mono(drawable)
                LOOK_TINT -> tint(drawable)
                LOOK_TILE -> tile(drawable, grey = false)
                LOOK_SLATE -> tile(drawable, grey = true)
                LOOK_CLAY, LOOK_GRADIENT, LOOK_GLASS, LOOK_HYPER -> IconPacks.render(drawable, packageName, label, look)
                else -> null
            }
        }.getOrNull()

    // ---- dark tile (rangeen) aur graphite tile (grey) ----

    /**
     * Icon ka glyph dark glossy tile par: Dark tile = glyph apne rang mein,
     * Grey tile = glyph halke grey mein. Tile poora square hai, Compose mein corners clip hote hain.
     */
    private fun tile(drawable: Drawable, grey: Boolean): Bitmap {
        val glyph = glyphBitmap(drawable)
        val px = IntArray(SIZE * SIZE)
        glyph.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)

        // Glyph ki average brightness (alpha ke hisaab se): kaala glyph dark tile par dikhta nahi.
        var lumSum = 0f
        var weight = 0f
        for (p in px) {
            val a = (p ushr 24) / 255f
            if (a < 0.05f) continue
            lumSum += lumOf(p) * a
            weight += a
        }
        val avg = if (weight > 0f) lumSum / weight else 1f

        val lightTile = !grey && avg < 0.22f
        if (grey) {
            val invert = avg < 0.4f
            for (i in px.indices) {
                val p = px[i]
                val a = p ushr 24
                if (a == 0) continue
                val l = lumOf(p)
                val v = if (invert) 1f - l else l
                val g = ((0.52f + 0.48f * v) * 255f).toInt().coerceIn(0, 255)
                px[i] = (a shl 24) or (g shl 16) or (g shl 8) or g
            }
            glyph.setPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        }

        val top: Int
        val bottom: Int
        if (lightTile) {
            top = 0xFFF4F4F7.toInt()
            bottom = 0xFFD5D6DB.toInt()
        } else if (grey) {
            top = 0xFF383A40.toInt()
            bottom = 0xFF1B1C20.toInt()
        } else {
            top = 0xFF2B2E36.toInt()
            bottom = 0xFF0E1013.toInt()
        }

        val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, 0f, SIZE.toFloat(), top, bottom, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, SIZE.toFloat(), SIZE.toFloat(), paint)

        // Halki chamak: upar ke aadhe hisse mein.
        val gloss = Paint(Paint.ANTI_ALIAS_FLAG)
        gloss.shader = LinearGradient(
            0f, 0f, 0f, SIZE * 0.55f,
            if (lightTile) 0x33FFFFFF else 0x16FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, SIZE.toFloat(), SIZE * 0.55f, gloss)

        canvas.drawBitmap(glyph, 0f, 0f, null)
        glyph.recycle()
        return out
    }

    private fun lumOf(p: Int): Float {
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        return (0.299f * r + 0.587f * g + 0.114f * b) / 255f
    }

    /** Adaptive icon ka foreground (rangeen glyph); legacy icon ho to poora icon thoda chhota karke. */
    internal fun glyphBitmap(drawable: Drawable): Bitmap = glyphWithSource(drawable).first

    /**
     * Glyph bitmap aur ye ki wo kahan se aaya: true = adaptive foreground layer (sirf glyph),
     * false = poora (legacy) icon thoda chhota karke.
     */
    internal fun glyphWithSource(drawable: Drawable): Pair<Bitmap, Boolean> {
        if (drawable is AdaptiveIconDrawable) {
            val fg: Drawable? = drawable.foreground
            if (fg != null) {
                val layer = renderLayer(fg)
                if (coverage(alphaOf(layer)) in 0.02f..0.9f) return Pair(layer, true)
                layer.recycle()
            }
        }
        val flat = flatten(drawable)
        val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val inset = SIZE * 14 / 100
        Canvas(out).drawBitmap(flat, null, Rect(inset, inset, SIZE - inset, SIZE - inset), null)
        flat.recycle()
        return Pair(out, false)
    }

    // ---- duotone ----

    private fun tint(drawable: Drawable): Bitmap {
        val src = flatten(drawable)
        val px = IntArray(SIZE * SIZE)
        src.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        for (i in px.indices) {
            val p = px[i]
            val a = p ushr 24
            if (a == 0) continue
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val t = ((0.299f * r + 0.587f * g + 0.114f * b) / 255f).coerceIn(0f, 1f)
            val nr = (DARK_R + (LIGHT_R - DARK_R) * t).toInt()
            val ng = (DARK_G + (LIGHT_G - DARK_G) * t).toInt()
            val nb = (DARK_B + (LIGHT_B - DARK_B) * t).toInt()
            px[i] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
        }
        src.setPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        return src
    }

    // ---- monochrome wireframe ----

    /** Safed outline (alpha mein); rang Compose mein theme ke hisaab se lagta hai. */
    private fun mono(drawable: Drawable): Bitmap {
        val mask = glyphMask(drawable)
        val eroded = erode(mask, SIZE, SIZE, 2)
        val px = IntArray(SIZE * SIZE)
        for (i in px.indices) {
            val edge = (mask[i] - eroded[i]).coerceIn(0f, 1f)
            px[i] = ((edge * 255f).toInt() shl 24) or 0xFFFFFF
        }
        val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        return out
    }

    /** Icon ka glyph: themed monochrome layer > adaptive foreground > luminance se nikala hua. */
    internal fun glyphMask(drawable: Drawable): FloatArray {
        if (drawable is AdaptiveIconDrawable) {
            val themed: Drawable? = if (Build.VERSION.SDK_INT >= 33) drawable.monochrome else null
            val layer: Drawable? = themed ?: drawable.foreground
            if (layer != null) {
                val m = alphaOf(renderLayer(layer))
                if (coverage(m) in 0.03f..0.85f) return m
            }
        }
        val flat = flatten(drawable)
        val lum = lumMask(flat)
        if (coverage(lum) in 0.03f..0.85f) return lum
        return alphaOf(flat)
    }

    /** Adaptive layer 108dp ka hota hai, beech ka 72dp (2/3) dikhta hai: wahi crop karte hain. */
    private fun renderLayer(layer: Drawable): Bitmap {
        val big = Bitmap.createBitmap(BIG, BIG, Bitmap.Config.ARGB_8888)
        layer.setBounds(0, 0, BIG, BIG)
        layer.draw(Canvas(big))
        val inset = BIG / 6
        val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(
            big,
            Rect(inset, inset, BIG - inset, BIG - inset),
            Rect(0, 0, SIZE, SIZE),
            null
        )
        big.recycle()
        return out
    }

    internal fun flatten(drawable: Drawable): Bitmap {
        val bmp = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, SIZE, SIZE)
        drawable.draw(Canvas(bmp))
        return bmp
    }

    private fun alphaOf(bmp: Bitmap): FloatArray {
        val px = IntArray(SIZE * SIZE)
        bmp.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        return FloatArray(px.size) { (px[it] ushr 24) / 255f }
    }

    internal fun coverage(mask: FloatArray): Float {
        if (mask.isEmpty()) return 0f
        var sum = 0f
        for (v in mask) sum += v
        return sum / mask.size
    }

    /** Legacy icons ke liye: kinaron ke rang se jo pixel alag dikhe wahi glyph. */
    private fun lumMask(src: Bitmap): FloatArray {
        val px = IntArray(SIZE * SIZE)
        src.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)
        val lum = FloatArray(px.size)
        val alpha = FloatArray(px.size)
        var sum = 0f
        var n = 0
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) {
                val i = y * SIZE + x
                val p = px[i]
                alpha[i] = (p ushr 24) / 255f
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                lum[i] = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                val border = x < 6 || y < 6 || x >= SIZE - 6 || y >= SIZE - 6
                if (border && alpha[i] > 0.9f) {
                    sum += lum[i]
                    n++
                }
            }
        }
        val bg = if (n > 0) sum / n else 0.5f
        val out = FloatArray(px.size)
        for (i in px.indices) {
            val d = Math.abs(lum[i] - bg)
            out[i] = if (alpha[i] > 0.5f) ((d - 0.2f) / 0.2f).coerceIn(0f, 1f) else 0f
        }
        return out
    }

    /** Box-min (erosion), do pass mein: pehle x phir y. Kinare par edge-replicate. */
    private fun erode(src: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        val tmp = FloatArray(src.size)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var m = 1f
                for (k in -r..r) {
                    val xx = (x + k).coerceIn(0, w - 1)
                    val v = src[y * w + xx]
                    if (v < m) m = v
                }
                tmp[y * w + x] = m
            }
        }
        val out = FloatArray(src.size)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var m = 1f
                for (k in -r..r) {
                    val yy = (y + k).coerceIn(0, h - 1)
                    val v = tmp[yy * w + x]
                    if (v < m) m = v
                }
                out[y * w + x] = m
            }
        }
        return out
    }
}

