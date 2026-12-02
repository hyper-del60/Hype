package com.mist.launcher

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.cos
import kotlin.math.sin

/** Chhote line-icons, Canvas se bane hain (koi icon library nahi chahiye). */
enum class Glyph { RECENT, HIDDEN, FOCUS, DOTS, MUSIC, SETTINGS, SEARCH, KEYBOARD, MORE, STAR, RING }

@Composable
fun GlyphIcon(glyph: Glyph, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val c = center
        val sw = w * 0.085f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        when (glyph) {
            Glyph.RECENT -> {
                drawCircle(tint, radius = w * 0.34f, center = c, style = stroke)
                drawLine(tint, c, Offset(c.x, c.y - w * 0.19f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(
                    tint, c, Offset(c.x + w * 0.14f, c.y + w * 0.08f),
                    strokeWidth = sw, cap = StrokeCap.Round
                )
            }

            Glyph.HIDDEN -> {
                drawOval(
                    tint,
                    topLeft = Offset(c.x - w * 0.36f, c.y - w * 0.2f),
                    size = Size(w * 0.72f, w * 0.4f),
                    style = stroke
                )
                drawCircle(tint, radius = w * 0.08f, center = c)
                drawLine(
                    tint, Offset(c.x - w * 0.3f, c.y + w * 0.3f), Offset(c.x + w * 0.3f, c.y - w * 0.3f),
                    strokeWidth = sw, cap = StrokeCap.Round
                )
            }

            Glyph.FOCUS -> {
                drawCircle(tint, radius = w * 0.34f, center = c, style = stroke)
                drawCircle(tint, radius = w * 0.12f, center = c)
            }

            Glyph.DOTS -> {
                drawCircle(
                    tint, radius = w * 0.3f,
                    center = Offset(c.x - w * 0.04f, c.y + w * 0.04f), style = stroke
                )
                drawCircle(tint, radius = w * 0.11f, center = Offset(c.x + w * 0.26f, c.y - w * 0.26f))
            }

            Glyph.MUSIC -> {
                drawCircle(tint, radius = w * 0.13f, center = Offset(c.x - w * 0.1f, c.y + w * 0.22f))
                drawLine(
                    tint, Offset(c.x + w * 0.03f, c.y + w * 0.22f), Offset(c.x + w * 0.03f, c.y - w * 0.28f),
                    strokeWidth = sw, cap = StrokeCap.Round
                )
                drawLine(
                    tint, Offset(c.x + w * 0.03f, c.y - w * 0.28f), Offset(c.x + w * 0.26f, c.y - w * 0.12f),
                    strokeWidth = sw, cap = StrokeCap.Round
                )
            }

            Glyph.SETTINGS -> {
                drawCircle(tint, radius = w * 0.2f, center = c, style = stroke)
                for (i in 0 until 8) {
                    val a = Math.PI / 4 * i
                    val dx = cos(a).toFloat()
                    val dy = sin(a).toFloat()
                    drawLine(
                        tint,
                        Offset(c.x + dx * w * 0.28f, c.y + dy * w * 0.28f),
                        Offset(c.x + dx * w * 0.38f, c.y + dy * w * 0.38f),
                        strokeWidth = sw * 1.3f, cap = StrokeCap.Round
                    )
                }
            }

            Glyph.SEARCH -> {
                val r = w * 0.24f
                val cc = Offset(c.x - w * 0.06f, c.y - w * 0.06f)
                drawCircle(tint, radius = r, center = cc, style = stroke)
                drawLine(
                    tint,
                    Offset(cc.x + r * 0.72f, cc.y + r * 0.72f),
                    Offset(c.x + w * 0.32f, c.y + w * 0.32f),
                    strokeWidth = sw, cap = StrokeCap.Round
                )
            }

            Glyph.KEYBOARD -> {
                drawRoundRect(
                    tint,
                    topLeft = Offset(c.x - w * 0.39f, c.y - w * 0.24f),
                    size = Size(w * 0.78f, w * 0.48f),
                    cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
                    style = stroke
                )
                for (i in 0..3) {
                    drawCircle(tint, radius = w * 0.035f, center = Offset(c.x - w * 0.21f + i * w * 0.14f, c.y - w * 0.09f))
                }
                for (i in 0..2) {
                    drawCircle(tint, radius = w * 0.035f, center = Offset(c.x - w * 0.14f + i * w * 0.14f, c.y + w * 0.02f))
                }
                drawLine(
                    tint, Offset(c.x - w * 0.18f, c.y + w * 0.14f), Offset(c.x + w * 0.18f, c.y + w * 0.14f),
                    strokeWidth = sw * 0.8f, cap = StrokeCap.Round
                )
            }

            Glyph.MORE -> {
                for (k in -1..1) {
                    drawCircle(tint, radius = w * 0.07f, center = Offset(c.x, c.y + k * w * 0.24f))
                }
            }

            Glyph.STAR -> {
                val outer = w * 0.46f
                val inner = outer * 0.42f
                val path = Path()
                for (i in 0 until 10) {
                    val radius = if (i % 2 == 0) outer else inner
                    val a = Math.PI / 5 * i - Math.PI / 2
                    val x = c.x + (radius * cos(a)).toFloat()
                    val y = c.y + (radius * sin(a)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                drawPath(path, tint, style = Stroke(width = w * 0.1f, join = StrokeJoin.Round))
            }

            Glyph.RING -> {
                drawCircle(tint, radius = w * 0.3f, center = c, style = Stroke(width = w * 0.16f))
            }
        }
    }
}
