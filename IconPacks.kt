package com.mist.launcher

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable

/**
 * Teen naye icon looks: 3D Soft-Clay, Modern Gradient aur Dark Glass.
 * Designed icons (IconData.kt) vector layers se bante hain; jo app list mein nahi hai
 * uska icon uske asli icon se usi style mein banta hai.
 */
object IconPacks {

    /** Pack icons ka bitmap size (px). */
    const val PS = 160

    private const val NEXP = 4.2

    /** Hyper dark ka squircle (screenshot ke kone se naapa): NEXP se thoda gol. */
    private const val HYPER_NEXP = 4.6
    private val GLASS_TOP = 0xFF23252B.toInt()
    private val GLASS_BOT = 0xFF15161A.toInt()

    fun render(drawable: Drawable, packageName: String, label: String, look: Int): Bitmap {
        val id = IconData.idFor(packageName, label)
        val table = when (look) {
            LOOK_CLAY -> IconData.CLAY
            LOOK_GRADIENT -> IconData.GRAD
            else -> IconData.GLASS
        }
        val spec: PackSpec? = if (id != null) table[id] else null
        val out = Bitmap.createBitmap(PS, PS, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        if (look == LOOK_HYPER) {
            // Glyph Dark glass ke designed glyphs se (agar app ka design hai), tile apna alag.
            renderHyper(canvas, drawable, spec)
            return out
        }
        if (spec != null) {
            drawTile(canvas, look, spec.top, spec.bot, spec.glow)
            val gb = Bitmap.createBitmap(PS, PS, Bitmap.Config.ARGB_8888)
            drawLayers(Canvas(gb), spec.layers, spec.mono, spec.gs, spec.gdy)
            compose(canvas, gb, look)
        } else {
            fallback(canvas, drawable, look)
        }
        return out
    }

    // ---------------------------------------------------------------- tiles

    private fun drawTile(canvas: Canvas, look: Int, top: Int, bot: Int, glow: Int) {
        val s = PS.toFloat()
        when (look) {
            LOOK_CLAY -> tileClay(canvas, s, top, bot)
            LOOK_GRADIENT -> tileGrad(canvas, s, top, bot, glow)
            else -> tileGlass(canvas, s, if (top == 0) GLASS_TOP else top, if (bot == 0) GLASS_BOT else bot)
        }
    }

    private fun tileClay(c: Canvas, s: Float, top: Int, bot: Int) {
        val ins = 0.05f * s
        val sq = squircle(ins, ins, s - ins, s - ins)
        shadowOf(c, sq, 0.03f * s, 0.035f * s, 0x59000000)
        c.save()
        c.clipPath(sq)
        c.drawPaint(shaderPaint(lin(0f, ins, s * 0.35f, s, top, bot)))
        // gol (puffy) shading: kinaron par gehra, upar-left mein chamak
        c.drawPaint(
            shaderPaint(
                RadialGradient(
                    s * 0.40f, s * 0.34f, s * 0.72f,
                    intArrayOf(0x00000000, 0x00000000, 0x38000000), floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            )
        )
        c.drawPaint(
            shaderPaint(
                RadialGradient(
                    s * 0.30f, s * 0.20f, s * 0.55f,
                    intArrayOf(0x33FFFFFF, 0x00FFFFFF), floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
            )
        )
        c.restore()
        c.save()
        c.clipPath(sq)
        c.drawPath(sq, strokePaint(lin(0f, ins, 0f, s * 0.5f, 0x40FFFFFF, 0x00FFFFFF), 0.012f * s))
        c.restore()
    }

    private fun tileGrad(c: Canvas, s: Float, c1: Int, c2: Int, glow: Int) {
        val ins = 0.05f * s
        val sq = squircle(ins, ins, s - ins, s - ins)
        shadowOf(c, sq, 0.025f * s, 0.03f * s, 0x4D000000)
        c.save()
        c.clipPath(sq)
        c.drawPaint(shaderPaint(lin(ins, ins, s - ins, s - ins, c1, c2)))
        c.drawPaint(shaderPaint(lin(0f, ins, 0f, s * 0.55f, 0x30FFFFFF, 0x00FFFFFF)))
        if (glow != 0) {
            val strong = (glow and 0x00FFFFFF) or 0xBF000000.toInt()
            val none = glow and 0x00FFFFFF
            c.drawPaint(
                shaderPaint(
                    RadialGradient(
                        s * 0.95f, s, s * 0.6f,
                        intArrayOf(strong, none), floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP
                    )
                )
            )
        }
        c.restore()
        c.drawPath(sq, strokePaint(lin(0f, ins, 0f, s, 0x55FFFFFF, 0x10FFFFFF), 0.010f * s))
    }

    private fun tileGlass(c: Canvas, s: Float, top: Int, bot: Int) {
        val ins = 0.04f * s
        val sq = squircle(ins, ins, s - ins, s - ins)
        shadowOf(c, sq, 0.02f * s, 0.03f * s, 0x66000000)
        // bahar ki halki rim + andar ka gehra body
        c.drawPath(sq, shaderPaint(lin(0f, ins, 0f, s - ins, shade(top, 0.28f), shade(bot, 0.12f))))
        val rim = 0.028f * s
        val inner = squircle(ins + rim, ins + rim, s - ins - rim, s - ins - rim)
        c.drawPath(inner, shaderPaint(lin(0f, ins, 0f, s - ins, top, bot)))
        c.save()
        c.clipPath(inner)
        c.drawPaint(shaderPaint(lin(0f, ins, 0f, s * 0.5f, 0x18FFFFFF, 0x00FFFFFF)))
        c.restore()
        c.drawPath(sq, strokePaint(lin(0f, ins, 0f, s, 0x40FFFFFF, 0x08FFFFFF), 0.008f * s))
    }

    // ---------------------------------------------------------------- Hyper dark (HyperOS jaisa)

    private fun renderHyper(canvas: Canvas, drawable: Drawable, spec: PackSpec?) {
        tileHyper(canvas, PS.toFloat())
        val gb = Bitmap.createBitmap(PS, PS, Bitmap.Config.ARGB_8888)
        val gc = Canvas(gb)
        if (spec != null) {
            drawLayers(gc, spec.layers, spec.mono, spec.gs, spec.gdy)
        } else {
            hyperGlyph(gc, drawable)
        }
        canvas.drawBitmap(gb, 0f, 0f, null)
        gb.recycle()
    }

    /**
     * Screenshot jaisa tile: lagbhag kaala squircle (upar #232324 se neeche #09090A),
     * ek patli bevel line (upar sabse chamakdar, bagal mein halki, neeche thodi), glyph par koi shadow nahi.
     */
    private fun tileHyper(c: Canvas, s: Float) {
        // Screenshot mein tile poora dabba bharta hai (bahar koi margin nahi), isliye inset sirf bevel ke liye.
        val ins = 0.006f * s
        val sq = squircle(ins, ins, s - ins, s - ins, HYPER_NEXP)
        // Kaali screen par dikhta nahi; wallpaper par tile ko halka uthata hai.
        shadowOf(c, sq, 0.008f * s, 0.014f * s, 0x4D000000)
        c.drawPath(sq, shaderPaint(lin(0f, ins, 0f, s - ins, 0xFF232324.toInt(), 0xFF09090A.toInt())))
        val rim = Paint(Paint.ANTI_ALIAS_FLAG)
        rim.shader = LinearGradient(
            0f, ins, 0f, s - ins,
            intArrayOf(0x78FFFFFF, 0x12FFFFFF, 0x0EFFFFFF, 0x30FFFFFF),
            floatArrayOf(0f, 0.3f, 0.7f, 1f),
            Shader.TileMode.CLAMP
        )
        rim.style = Paint.Style.STROKE
        rim.strokeWidth = 0.012f * s
        c.drawPath(sq, rim)
    }

    /**
     * Designed glyph na ho to app ka asli glyph, tile par bada:
     * rangeen glyph jaisa hai waisa; safed glyph (jaise WhatsApp ka phone) app ke apne rang mein;
     * gehra glyph halka silhouette (kaale tile par dikhe), taaki tile par hamesha rangeen / roshan glyph rahe.
     */
    private fun hyperGlyph(gc: Canvas, drawable: Drawable) {
        val s = PS.toFloat()
        val pair = IconStyler.glyphWithSource(drawable)
        val glyph = pair.first
        val isLayer = pair.second
        if (isLayer) {
            val n = glyph.width
            val px = IntArray(n * n)
            glyph.getPixels(px, 0, n, 0, 0, n, n)
            val avg = avgLum(glyph)
            var tint = 0
            if (avg < 0.2f) {
                tint = 0xEDEDEF
            } else if (avg > 0.88f && drawable is AdaptiveIconDrawable) {
                val hsv = FloatArray(3)
                Color.colorToHSV(dominant(drawable), hsv)
                if (hsv[1] >= 0.25f) {
                    hsv[2] = hsv[2].coerceAtLeast(0.8f)
                    tint = Color.HSVToColor(hsv) and 0xFFFFFF
                }
            }
            if (tint != 0) {
                for (i in px.indices) {
                    val a = px[i] ushr 24
                    if (a != 0) px[i] = (a shl 24) or tint
                }
                glyph.setPixels(px, 0, n, 0, 0, n, n)
            }
        }
        // Layer ka kala hissa pehle se 1/6 kata hua hai; poora legacy icon (pehle se chhota kiya hua) thoda aur bada.
        val inset = (if (isLayer) 0.12f else 0.06f) * s
        val smooth = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        gc.drawBitmap(glyph, null, RectF(inset, inset, s - inset, s - inset), smooth)
        glyph.recycle()
    }

    private fun shadowOf(c: Canvas, shape: Path, dy: Float, blur: Float, color: Int) {
        val moved = Path(shape)
        moved.offset(0f, dy)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = color
        p.maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
        c.drawPath(moved, p)
    }

    // ---------------------------------------------------------------- glyph layers

    /** Glyph bitmap ke neeche halka shadow, phir glyph. */
    private fun compose(canvas: Canvas, gb: Bitmap, look: Int) {
        val dy = if (look == LOOK_CLAY) 0.012f else 0.010f
        val blur = when (look) {
            LOOK_CLAY -> 0.018f
            LOOK_GRADIENT -> 0.016f
            else -> 0.014f
        }
        val color = when (look) {
            LOOK_CLAY -> 0x59000000
            LOOK_GRADIENT -> 0x40000000
            else -> 0x66000000
        }
        val blurPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        blurPaint.maskFilter = BlurMaskFilter(blur * PS, BlurMaskFilter.Blur.NORMAL)
        val off = IntArray(2)
        val shadow = gb.extractAlpha(blurPaint, off)
        val sp = Paint(Paint.ANTI_ALIAS_FLAG)
        sp.color = color
        canvas.drawBitmap(shadow, off[0].toFloat(), off[1].toFloat() + dy * PS, sp)
        shadow.recycle()
        canvas.drawBitmap(gb, 0f, 0f, null)
        gb.recycle()
    }

    private fun drawLayers(c: Canvas, layers: Array<String>, mono: Boolean, gs: Float, gdy: Float) {
        val k = PS / 100f
        c.save()
        c.translate(PS / 2f, PS / 2f + gdy * k)
        c.scale(k * gs, k * gs)
        c.translate(-50f, -50f)
        for (line in layers) {
            val f = line.split('|')
            val kind = f[0]
            val path = parsePath(f[2], f[1].contains('e'))
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            when (kind) {
                "F" -> {
                    val col = argb(f[3])
                    p.color = if (mono) (col and 0xFF000000.toInt()) or 0x00FFFFFF else col
                }
                "G" -> {
                    if (mono) {
                        p.color = -1
                    } else {
                        p.shader = LinearGradient(
                            f[5].toFloat(), f[6].toFloat(), f[7].toFloat(), f[8].toFloat(),
                            argb(f[3]), argb(f[4]), Shader.TileMode.CLAMP
                        )
                    }
                }
                "S" -> {
                    val col = argb(f[4])
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = f[3].toFloat()
                    p.strokeCap = Paint.Cap.ROUND
                    p.strokeJoin = Paint.Join.ROUND
                    p.color = if (mono) (col and 0xFF000000.toInt()) or 0x00FFFFFF else col
                }
                else -> {
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = f[3].toFloat()
                    p.strokeCap = Paint.Cap.ROUND
                    p.strokeJoin = Paint.Join.ROUND
                    if (mono) {
                        p.color = -1
                    } else {
                        p.shader = LinearGradient(
                            f[6].toFloat(), f[7].toFloat(), f[8].toFloat(), f[9].toFloat(),
                            argb(f[4]), argb(f[5]), Shader.TileMode.CLAMP
                        )
                    }
                }
            }
            c.drawPath(path, p)
        }
        c.restore()
    }

    private fun argb(hex: String): Int = hex.toLong(16).toInt()

    /** Path text: M x y | L x y | C x1 y1 x2 y2 x y | Q x1 y1 x y | Z (sab absolute, space se alag). */
    private fun parsePath(d: String, evenOdd: Boolean): Path {
        val p = Path()
        val t = d.split(' ')
        var i = 0
        while (i < t.size) {
            when (t[i]) {
                "M" -> {
                    p.moveTo(t[i + 1].toFloat(), t[i + 2].toFloat())
                    i += 3
                }
                "L" -> {
                    p.lineTo(t[i + 1].toFloat(), t[i + 2].toFloat())
                    i += 3
                }
                "C" -> {
                    p.cubicTo(
                        t[i + 1].toFloat(), t[i + 2].toFloat(), t[i + 3].toFloat(),
                        t[i + 4].toFloat(), t[i + 5].toFloat(), t[i + 6].toFloat()
                    )
                    i += 7
                }
                "Q" -> {
                    p.quadTo(t[i + 1].toFloat(), t[i + 2].toFloat(), t[i + 3].toFloat(), t[i + 4].toFloat())
                    i += 5
                }
                else -> {
                    if (t[i] == "Z") p.close()
                    i += 1
                }
            }
        }
        if (evenOdd) p.fillType = Path.FillType.EVEN_ODD
        return p
    }

    // ---------------------------------------------------------------- fallback (design nahi bana hua app)

    private fun fallback(canvas: Canvas, drawable: Drawable, look: Int) {
        val s = PS.toFloat()
        val gb = Bitmap.createBitmap(PS, PS, Bitmap.Config.ARGB_8888)
        val gc = Canvas(gb)
        val smooth = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        if (look == LOOK_GLASS) {
            val glyph = IconStyler.glyphBitmap(drawable)
            val dark = avgLum(glyph) < 0.22f
            val top = if (dark) 0xFFF4F4F7.toInt() else 0
            val bot = if (dark) 0xFFD5D6DB.toInt() else 0
            drawTile(canvas, look, top, bot, 0)
            val inset = 0.19f * s
            gc.drawBitmap(glyph, null, RectF(inset, inset, s - inset, s - inset), smooth)
            glyph.recycle()
        } else {
            val hsv = FloatArray(3)
            Color.colorToHSV(dominant(drawable), hsv)
            if (hsv[1] >= 0.12f) {
                hsv[1] = Math.max(hsv[1], 0.4f)
                hsv[2] = hsv[2].coerceIn(0.55f, 0.85f)
            } else {
                // Safed / grey icon: halka tile par safed glyph dikhta nahi, isliye gehra grey.
                hsv[2] = hsv[2].coerceIn(0.30f, 0.50f)
            }
            // Peela jaise chamakdar rang par bhi safed glyph dikhe: jab tak tile halka hai gehra karo.
            while (hsv[2] > 0.4f && lumOfHsv(hsv) > 0.6f) hsv[2] -= 0.05f
            val top: Int
            val bot: Int
            if (look == LOOK_CLAY) {
                top = hsvShift(hsv, 0f, 0.08f)
                bot = hsvShift(hsv, 0f, -0.10f)
            } else {
                top = hsvShift(hsv, 14f, 0.10f)
                bot = hsvShift(hsv, -14f, -0.12f)
            }
            drawTile(canvas, look, top, bot, 0)

            val mask = IconStyler.glyphMask(drawable)
            val cov = IconStyler.coverage(mask)
            val n = IconStyler.SIZE
            val inset = 0.14f * s
            val dst = RectF(inset, inset, s - inset, s - inset)
            if (cov >= 0.02f && cov <= 0.8f) {
                val px = IntArray(n * n)
                for (i in px.indices) {
                    px[i] = ((mask[i] * 255f).toInt().coerceIn(0, 255) shl 24) or 0x00FFFFFF
                }
                val sil = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
                sil.setPixels(px, 0, n, 0, 0, n, n)
                gc.drawBitmap(sil, null, dst, smooth)
                sil.recycle()
            } else {
                val glyph = IconStyler.glyphBitmap(drawable)
                gc.drawBitmap(glyph, null, dst, smooth)
                glyph.recycle()
            }
        }
        compose(canvas, gb, look)
    }

    private fun lumOfHsv(hsv: FloatArray): Float {
        val c = Color.HSVToColor(hsv)
        return (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f
    }

    private fun hsvShift(hsv: FloatArray, hueDelta: Float, value: Float): Int {
        var h = hsv[0] + hueDelta
        if (h < 0f) h += 360f
        if (h >= 360f) h -= 360f
        return Color.HSVToColor(floatArrayOf(h, hsv[1], (hsv[2] + value).coerceIn(0f, 1f)))
    }

    /** Icon ka asli rang: jo pixel rangeen aur chamakdar hain unka average. */
    private fun dominant(drawable: Drawable): Int {
        val n = IconStyler.SIZE
        val flat = IconStyler.flatten(drawable)
        val px = IntArray(n * n)
        flat.getPixels(px, 0, n, 0, 0, n, n)
        flat.recycle()
        val hsv = FloatArray(3)
        var r = 0.0
        var g = 0.0
        var b = 0.0
        var w = 0.0
        for (p in px) {
            if ((p ushr 24) < 200) continue
            Color.colorToHSV(p, hsv)
            val wt = (hsv[1] * hsv[2]).toDouble() + 0.02
            r += ((p shr 16) and 0xFF) * wt
            g += ((p shr 8) and 0xFF) * wt
            b += (p and 0xFF) * wt
            w += wt
        }
        if (w <= 0.0) return 0xFF6B7280.toInt()
        return Color.rgb((r / w).toInt(), (g / w).toInt(), (b / w).toInt())
    }

    private fun avgLum(bmp: Bitmap): Float {
        val n = bmp.width
        val px = IntArray(n * n)
        bmp.getPixels(px, 0, n, 0, 0, n, n)
        var sum = 0f
        var weight = 0f
        for (p in px) {
            val a = (p ushr 24) / 255f
            if (a < 0.05f) continue
            val l = (0.299f * ((p shr 16) and 0xFF) + 0.587f * ((p shr 8) and 0xFF) + 0.114f * (p and 0xFF)) / 255f
            sum += l * a
            weight += a
        }
        return if (weight > 0f) sum / weight else 1f
    }

    // ---------------------------------------------------------------- small helpers

    private fun squircle(l: Float, t: Float, r: Float, b: Float, n: Double = NEXP): Path {
        val p = Path()
        val cx = (l + r) / 2f
        val cy = (t + b) / 2f
        val hw = (r - l) / 2f
        val hh = (b - t) / 2f
        val steps = 120
        for (i in 0 until steps) {
            val a = 2.0 * Math.PI * i / steps
            val c = Math.cos(a)
            val sn = Math.sin(a)
            val x = cx + hw * Math.copySign(Math.pow(Math.abs(c), 2.0 / n), c)
            val y = cy + hh * Math.copySign(Math.pow(Math.abs(sn), 2.0 / n), sn)
            if (i == 0) p.moveTo(x.toFloat(), y.toFloat()) else p.lineTo(x.toFloat(), y.toFloat())
        }
        p.close()
        return p
    }

    private fun lin(x0: Float, y0: Float, x1: Float, y1: Float, c0: Int, c1: Int): Shader =
        LinearGradient(x0, y0, x1, y1, c0, c1, Shader.TileMode.CLAMP)

    private fun shaderPaint(sh: Shader): Paint {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = sh
        return p
    }

    private fun strokePaint(sh: Shader, width: Float): Paint {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = sh
        p.style = Paint.Style.STROKE
        p.strokeWidth = width
        return p
    }

    private fun mix(c0: Int, c1: Int, t: Float): Int {
        val a = Color.alpha(c0) + (Color.alpha(c1) - Color.alpha(c0)) * t
        val r = Color.red(c0) + (Color.red(c1) - Color.red(c0)) * t
        val g = Color.green(c0) + (Color.green(c1) - Color.green(c0)) * t
        val b = Color.blue(c0) + (Color.blue(c1) - Color.blue(c0)) * t
        return Color.argb(a.toInt(), r.toInt(), g.toInt(), b.toInt())
    }

    private fun shade(c: Int, k: Float): Int =
        mix(c, if (k > 0f) -1 else 0xFF000000.toInt(), Math.abs(k))
}



        
