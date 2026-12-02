package com.mist.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/** Rail ke sabse upar wala star: list ke top par jaata hai. */
const val RAIL_STAR = '*'

/**
 * Right-edge wave rail: upar star, phir letters, aakhir mein '#' (ring).
 * Ungli ke paas ka rail left mein curve hota hai (wave), aur ungli ki height par
 * ek floating bubble active letter (ya star) ko highlight karta hai.
 * Har naye letter par halka haptic aata hai.
 *
 * Ungli ki y position bahar (state) mein rakhi hai, taaki home aur drawer ke rail
 * ek hi wave dikhayein jab ungli home se shuru hoke drawer mein chali jaye.
 *
 * `modifier` se rail ki jagah milti hai; rail us jagah ke neeche-right kone mein baithta hai.
 */
@Composable
fun AlphabetScroller(
    letters: List<Char>,
    touchY: Float,
    onTouchY: (Float) -> Unit,
    onLetter: (Char) -> Unit,
    onRelease: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalTheme.current
    val items = remember(letters) { listOf(RAIL_STAR) + letters }
    var heightPx by remember { mutableIntStateOf(0) }
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val maxShift = with(density) { 52.dp.toPx() }
    val bubbleSize = 56.dp
    val bubblePx = with(density) { bubbleSize.toPx() }
    val bubbleX = with(density) { (-96).dp.roundToPx() }
    val currentOnTouchY by rememberUpdatedState(onTouchY)
    val currentOnLetter by rememberUpdatedState(onLetter)
    val currentOnRelease by rememberUpdatedState(onRelease)

    BoxWithConstraints(modifier) {
        val itemDp = minOf(24.dp, (maxHeight - 8.dp) / items.size)

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .width(48.dp)
                .height(itemDp * items.size)
                .onSizeChanged { heightPx = it.height }
                .pointerInput(items) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        var lastIndex = -1

                        fun handle(y: Float) {
                            val clamped = y.coerceIn(0f, heightPx.toFloat())
                            currentOnTouchY(clamped)
                            if (items.isEmpty() || heightPx <= 0) return
                            val index = (clamped / heightPx * items.size).toInt()
                                .coerceIn(0, items.lastIndex)
                            if (index != lastIndex) {
                                lastIndex = index
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                currentOnLetter(items[index])
                            }
                        }

                        down.consume()
                        handle(down.position.y)
                        drag(down.id) { change ->
                            change.consume()
                            handle(change.position.y)
                        }
                        currentOnTouchY(-1f)
                        currentOnRelease()
                    }
                }
        ) {
            val itemHeight = if (heightPx <= 0) 1f else heightPx.toFloat() / items.size

            items.forEachIndexed { index, ch ->
                val dist = if (touchY < 0f) 99f else abs(touchY - (index + 0.5f) * itemHeight) / itemHeight
                // Gaussian wave: touch ke paas ke letters left mein khinchte hain.
                val shift = if (touchY < 0f) 0f else -maxShift * exp(-(dist * dist) / 6f)
                val glow = if (touchY < 0f) 0f else exp(-(dist * dist) / 3f)
                val scale = 1f + 0.45f * glow
                val color = theme.text.copy(alpha = 0.85f + 0.15f * glow)

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .offset { IntOffset(shift.roundToInt(), 0) }
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        },
                    contentAlignment = Alignment.Center
                ) {
                    when (ch) {
                        RAIL_STAR -> {
                            GlyphIcon(Glyph.STAR, color, Modifier.size(15.dp))
                            Box(
                                Modifier
                                    .align(Alignment.BottomCenter)
                                    .width(34.dp)
                                    .height(1.dp)
                                    .background(color.copy(alpha = 0.5f))
                            )
                        }

                        '#' -> GlyphIcon(Glyph.RING, color, Modifier.size(12.dp))

                        else -> MistText(
                            text = ch.toString(),
                            style = TextStyle(
                                color = color,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }
        }

        // Floating bubble: ungli ki height par, wave ke left mein; active star / letter yahan dikhta hai.
        if (touchY >= 0f && heightPx > 0 && items.isNotEmpty()) {
            val active = items[(touchY / heightPx * items.size).toInt().coerceIn(0, items.lastIndex)]
            val topPx = constraints.maxHeight - heightPx
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset { IntOffset(bubbleX, (topPx + touchY - bubblePx / 2f).roundToInt()) }
                    .size(bubbleSize)
                    .shadow(8.dp, CircleShape)
                    .clip(CircleShape)
                    .background(theme.accent),
                contentAlignment = Alignment.Center
            ) {
                when (active) {
                    RAIL_STAR -> GlyphIcon(Glyph.STAR, theme.onAccent, Modifier.size(26.dp))

                    '#' -> GlyphIcon(Glyph.RING, theme.onAccent, Modifier.size(20.dp))

                    else -> MistText(
                        text = active.toString(),
                        style = TextStyle(
                            color = theme.onAccent,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
            }
        }
    }
}
