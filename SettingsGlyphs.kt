package com.mist.launcher

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.cos
import kotlin.math.sin

/** Settings hub ke naye line-icons (Glyphs.kt ke saath milkar chalte hain). */
enum class SGlyph { BACK, CHEVRON, CLOSE, PALETTE, HOME, APPS, BELL, HOURGLASS, HEADPHONES }

@Composable
fun SGlyphIcon(glyph: SGlyph, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val c = center
        val sw = w * 0.085f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        when (glyph) {
            SGlyph.BACK -> {
                drawLine(
                    tint, Offset(c.x + w * 0.1f, c.y - w * 0.26f), Offset(c.x - w * 0.14f, c.y),
                    strokeWidth = sw * 1.2f, cap = StrokeCap.Round
                )
                drawLine(
                    tint, Offset(c.x - w * 0.14f, c.y), Offset(c.x + w * 0.1f, c.y + w * 0.26f),
                    strokeWidth = sw * 1.2f, cap = StrokeCap.Round
                )
            }

            SGlyph.CHEVRON -> {
                drawLine(
                    tint, Offset(c.x - w * 0.1f, c.y - w * 0.26f), Offset(c.x + w * 0.14f, c.y),
                    strokeWidth = sw * 1.2f, cap = StrokeCap.Round
                )
                drawLine(
                    tint, Offset(c.x + w * 0.14f, c.y), Offset(c.x - w * 0.1f, c.y + w * 0.26f),
                    strokeWidth = sw * 1.2f, cap = StrokeCap.Round
                )
            }

            SGlyph.CLOSE -> {
                drawLine(
                    tint, Offset(c.x - w * 0.22f, c.y - w * 0.22f), Offset(c.x + w * 0.22f, c.y + w * 0.22f),
                    strokeWidth = sw * 1.2f, cap = StrokeCap.Round
                )
                drawLine(
                    tint, Offset(c.x + w * 0.22f, c.y - w * 0.22f), Offset(c.x - w * 0.22f, c.y + w * 0.22f),
                    strokeWidth = sw * 1.2f, cap = StrokeCap.Round
                )
            }

            SGlyph.PALETTE -> {
                drawCircle(tint, radius = w * 0.36f, center = c, style = stroke)
                for (i in 0 until 3) {
                    val a = Math.PI * 2 / 3 * i - Math.PI / 2
                    drawCircle(
                        tint, radius = w * 0.065f,
                        center = Offset(c.x + (w * 0.17f * cos(a)).toFloat(), c.y + (w * 0.17f * sin(a)).toFloat())
                    )
                }
            }

            SGlyph.HOME -> {
                drawLine(
                    tint, Offset(c.x - w * 0.36f, c.y - w * 0.02f), Offset(c.x, c.y - w * 0.34f),
                    strokeWidth = sw, cap = StrokeCap.Round
                )
                drawLine(
                    tint, Offset(c.x, c.y - w * 0.34f), Offset(c.x + w * 0.36f, c.y - w * 0.02f),
                    strokeWidth = sw, cap = StrokeCap.Round
                )
                drawRoundRect(
                    tint,
                    topLeft = Offset(c.x - w * 0.24f, c.y - w * 0.06f),
                    size = Size(w * 0.48f, w * 0.4f),
                    cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
                    style = stroke
                )
            }

            SGlyph.APPS -> {
                val s = w * 0.24f
                for (row in 0..1) {
                    for (col in 0..1) {
                        drawRoundRect(
                            tint,
                            topLeft = Offset(c.x - w * 0.3f + col * w * 0.36f, c.y - w * 0.3f + row * w * 0.36f),
                            size = Size(s, s),
                            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
                            style = stroke
                        )
                    }
                }
            }

            SGlyph.BELL -> {
                drawArc(
                    tint, startAngle = 180f, sweepAngle = 180f, useCenter = false,
                    topLeft = Offset(c.x - w * 0.2f, c.y - w * 0.32f), size = Size(w * 0.4f, w * 0.4f),
                    style = stroke
                )
                drawLine(
                    tint, Offset(c.x - w * 0.2f, c.y - w * 0.12f), Offset(c.x - w * 0.28f, c.y + w * 0.14f),
                    strokeWidth = sw, cap = StrokeCap.Round
                )
                drawLine(
                    tint, Offset(c.x + w * 0.2f, c.y - w * 0.12f), Offset(c.x + w * 0.28f, c.y + w * 0.14f),
                    strokeWidth = sw, cap = StrokeCap.Round
                )
                drawLine(
                    tint, Offset(c.x - w * 0.32f, c.y + w * 0.14f), Offset(c.x + w * 0.32f, c.y + w * 0.14f),
                    strokeWidth = sw, cap = StrokeCap.Round
                )
                drawCircle(tint, radius = w * 0.06f, center = Offset(c.x, c.y + w * 0.28f))
            }

            SGlyph.HOURGLASS -> {
                drawLine(
                    tint, Offset(c.x - w * 0.22f, c.y - w * 0.32f), Offset(c.x + w * 0.22f, c.y - w * 0.32f),
                    strokeWidth = sw, cap = StrokeCap.Round
                )
                drawLine(
                    tint, Offset(c.x - w * 0.22f, c.y + w * 0.32f), Offset(c.x + w * 0.22f, c.y + w * 0.32f),
                    strokeWidth = sw, cap = StrokeCap.Round
                )
                drawLine(
                    tint, Offset(c.x - w * 0.18f, c.y - w * 0.32f), Offset(c.x, c.y),
                    strokeWidth = sw, cap = StrokeCap.Round
                )
                drawLine(
                    tint, Offset(c.x + w * 0.18f, c.y - w * 0.32f), Offset(c.x, c.y),
                    strokeWidth = sw, cap = StrokeCap.Round
                )
                drawLine(
                    tint, Offset(c.x - w * 0.18f, c.y + w * 0.32f), Offset(c.x, c.y),
                    strokeWidth = sw, cap = StrokeCap.Round
                )
                drawLine(
                    tint, Offset(c.x + w * 0.18f, c.y + w * 0.32f), Offset(c.x, c.y),
                    strokeWidth = sw, cap = StrokeCap.Round
                )
            }

            SGlyph.HEADPHONES -> {
                drawArc(
                    tint, startAngle = 180f, sweepAngle = 180f, useCenter = false,
                    topLeft = Offset(c.x - w * 0.3f, c.y - w * 0.34f), size = Size(w * 0.6f, w * 0.6f),
                    style = stroke
                )
                drawRoundRect(
                    tint,
                    topLeft = Offset(c.x - w * 0.36f, c.y - w * 0.04f),
                    size = Size(w * 0.16f, w * 0.3f),
                    cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
                )
                drawRoundRect(
                    tint,
                    topLeft = Offset(c.x + w * 0.2f, c.y - w * 0.04f),
                    size = Size(w * 0.16f, w * 0.3f),
                    cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
                )
            }
        }
    }
}
