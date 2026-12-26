package com.mist.launcher

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun fmt(pattern: String, date: Date): String =
    SimpleDateFormat(pattern, Locale.getDefault()).format(date)

private fun fmtUpper(pattern: String, date: Date): String =
    fmt(pattern, date).uppercase(Locale.getDefault())

// ------------------------------------------------------------------ 1. Stacked Typography

/** Bada bold hour (grey) + minute (coral), neeche chhoti date. Beech mein. */
@Composable
fun TypographyClock(now: Long, is24: Boolean) {
    val theme = LocalTheme.current
    val date = Date(now)
    val hourColor = if (theme.darkIcons) Color(0xFF3C3F48) else Color(0xFF9195A1)
    // OLED theme (Midnight Glass) par minute warm beige, baaki themes par pehle jaisa.
    val minuteColor = if (theme.name == "OLED") Color(0xFFD8C8B0) else Color(0xFFFF7B68)
    val big = TextStyle(
        fontSize = 100.sp,
        lineHeight = 88.sp,
        fontWeight = FontWeight.Bold,
        shadow = theme.shadow
    )

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        MistText(text = fmt(if (is24) "HH" else "hh", date), style = big.copy(color = hourColor))
        MistText(text = fmt("mm", date), style = big.copy(color = minuteColor))
        MistText(
            text = fmtUpper("EEE, MMM d", date),
            modifier = Modifier.padding(top = 10.dp),
            style = TextStyle(
                color = theme.dim,
                fontSize = 17.sp,
                letterSpacing = 1.5.sp,
                fontWeight = FontWeight.Medium,
                shadow = theme.shadow
            )
        )
    }
}

// ------------------------------------------------------------------ 2. Geometric Ring

/**
 * Neon ring: bahar ka ring minute ka progress (aakhir mein moti pill), andar ka patla safed ring
 * din ka progress. Beech mein time, neeche date.
 */
@Composable
fun RingClock(now: Long, is24: Boolean) {
    val theme = LocalTheme.current
    val date = Date(now)
    val cal = Calendar.getInstance()
    cal.timeInMillis = now
    val minute = cal.get(Calendar.MINUTE)
    val minutesOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + minute

    val neon = Color(0xFF22E8F2)
    val minuteSweep = (minute / 60f * 360f).coerceAtLeast(8f)
    val daySweep = (minutesOfDay / 1440f * 360f).coerceAtLeast(6f)

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(214.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(214.dp)) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val outerR = size.minDimension / 2f - 16.dp.toPx()
                val innerR = outerR - 20.dp.toPx()
                val coreR = outerR - 40.dp.toPx()

                // bahar ka track
                drawCircle(color = neon.copy(alpha = 0.16f), radius = outerR, center = c, style = Stroke(width = 5.dp.toPx()))

                // minute arc (glow ki 3 layers)
                val outerTop = Offset(c.x - outerR, c.y - outerR)
                val outerSize = Size(outerR * 2f, outerR * 2f)
                val layers = listOf(Pair(18f, 0.10f), Pair(12f, 0.18f), Pair(6f, 0.95f))
                for (layer in layers) {
                    drawArc(
                        color = neon.copy(alpha = layer.second),
                        startAngle = -90f,
                        sweepAngle = minuteSweep,
                        useCenter = false,
                        topLeft = outerTop,
                        size = outerSize,
                        style = Stroke(width = layer.first.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // aakhir mein moti pill (minute ka nishaan)
                val pillStart = -90f + minuteSweep - 9f
                val pillLayers = listOf(Pair(30f, 0.12f), Pair(22f, 0.9f))
                for (layer in pillLayers) {
                    drawArc(
                        color = neon.copy(alpha = layer.second),
                        startAngle = pillStart,
                        sweepAngle = 9f,
                        useCenter = false,
                        topLeft = outerTop,
                        size = outerSize,
                        style = Stroke(width = layer.first.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // andar ka patla ring: din ka progress
                drawCircle(color = Color.White.copy(alpha = 0.14f), radius = innerR, center = c, style = Stroke(width = 2.dp.toPx()))
                drawArc(
                    color = Color.White.copy(alpha = 0.92f),
                    startAngle = -90f,
                    sweepAngle = daySweep,
                    useCenter = false,
                    topLeft = Offset(c.x - innerR, c.y - innerR),
                    size = Size(innerR * 2f, innerR * 2f),
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                )

                // sabse andar halka geometric circle
                drawCircle(color = Color.White.copy(alpha = 0.08f), radius = coreR, center = c, style = Stroke(width = 1.dp.toPx()))
            }
            MistText(
                text = fmt(if (is24) "HH:mm" else "h:mm", date),
                style = TextStyle(
                    color = theme.text,
                    fontSize = 40.sp,
                    fontWeight = FontWeight.ExtraLight,
                    shadow = theme.shadow
                )
            )
        }
        MistText(
            text = fmtUpper("EEEE, d MMMM", date),
            modifier = Modifier.padding(top = 10.dp),
            style = TextStyle(
                color = theme.dim,
                fontSize = 14.sp,
                letterSpacing = 2.sp,
                fontWeight = FontWeight.Medium,
                shadow = theme.shadow
            )
        )
    }
}

// ------------------------------------------------------------------ 3. Split-Card Gradient

private fun batteryNow(context: Context): Pair<Int, Boolean> {
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        ?: return Pair(-1, false)
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
        status == BatteryManager.BATTERY_STATUS_FULL
    val pct = if (level >= 0 && scale > 0) level * 100 / scale else -1
    return Pair(pct, charging)
}

/** Warm gradient card: left mein time + date, beech mein patli line, right mein battery aur din. */
@Composable
fun CardClock(now: Long, is24: Boolean) {
    val context = LocalContext.current
    val date = Date(now)
    var level by remember { mutableIntStateOf(-1) }
    var charging by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            val b = batteryNow(context)
            level = b.first
            charging = b.second
            delay(15_000)
        }
    }

    val cal = Calendar.getInstance()
    cal.timeInMillis = now
    val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
    val daysInYear = cal.getActualMaximum(Calendar.DAY_OF_YEAR)

    val shape = RoundedCornerShape(28.dp)
    val ink = Color(0xFFFFF4E4)
    val amber = Color(0xFFFFB45C)

    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFFB87B33), Color(0xFF4C3B27), Color(0xFF22242B))
                )
            )
            .border(0.8.dp, Color.White.copy(alpha = 0.12f), shape)
            .padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        Row(Modifier.fillMaxWidth().height(124.dp)) {
            Column(
                modifier = Modifier.weight(1.2f).fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                MistText(
                    text = fmt(if (is24) "HH:mm" else "hh:mm", date),
                    style = TextStyle(color = ink, fontSize = 40.sp, fontWeight = FontWeight.ExtraLight)
                )
                Column {
                    MistText(
                        text = fmt("EEEE, MMMM d", date),
                        maxLines = 1,
                        style = TextStyle(color = ink.copy(alpha = 0.85f), fontSize = 14.sp)
                    )
                    MistText(
                        text = fmtUpper("EEE", date),
                        modifier = Modifier.padding(top = 2.dp),
                        style = TextStyle(
                            color = amber,
                            fontSize = 14.sp,
                            letterSpacing = 1.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
            }

            Box(
                Modifier
                    .padding(horizontal = 14.dp)
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(Color.White.copy(alpha = 0.22f))
            )

            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                MistText(
                    text = if (charging) "CHARGING" else "BATTERY",
                    style = TextStyle(
                        color = ink.copy(alpha = 0.7f),
                        fontSize = 11.sp,
                        letterSpacing = 1.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
                Column {
                    MistText(
                        text = if (level >= 0) "$level%" else "--",
                        style = TextStyle(color = ink, fontSize = 30.sp, fontWeight = FontWeight.Light)
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.22f))
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(level.coerceIn(0, 100) / 100f)
                                .height(4.dp)
                                .background(Color.White)
                        )
                    }
                }
                MistText(
                    text = "DAY $dayOfYear / $daysInYear",
                    maxLines = 1,
                    style = TextStyle(
                        color = ink.copy(alpha = 0.7f),
                        fontSize = 11.sp,
                        letterSpacing = 1.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
        }
    }
}
