package com.mist.launcher

import android.Manifest
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Home par widgets: har widget ek card hai jiska design (Neo / Mono / Glass / Light), accent, size aur jagah
 * Settings > Widgets se badalti hai. Move mode mein (kisi bhi widget par long-press) ungli se khiskao.
 * Size badalne par card ke andar ka sab kuch ek saath chhota-bada hota hai (dp aur sp dono).
 */
@Composable
fun HomeWidgets(state: LauncherState) {
    val store = state.widgets
    val moving = store.moveMode
    if (!store.master && !moving) return
    val active = WidgetDefs.filter { store.cfg(it.id).on }
    if (active.isEmpty()) return

    val density = LocalDensity.current
    val topDp = with(density) { WindowInsets.statusBars.getTop(density).toDp().value }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val maxW = constraints.maxWidth
        val maxH = constraints.maxHeight
        // Jinki jagah badli nahi, unhe bina overlap ke ek ke baad ek bithao.
        val defaults = WidgetMath.packSlots(
            active.map { WidgetSlot(it.id, it.w * store.cfg(it.id).scale, it.h * store.cfg(it.id).scale) },
            maxWidth.value,
            16f,
            topDp + 24f,
            12f
        )

        if (moving) {
            // Peeche ki cheezein touch na len; halka parda taaki move mode samajh aaye.
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.38f))
                    .pointerInput(Unit) { detectTapGestures { } }
            )
        }

        active.forEach { def ->
            key(def.id) {
                WidgetHost(state, def, defaults[def.id] ?: (16f to 100f), maxW, maxH, moving)
            }
        }
    }
}

@Composable
private fun WidgetHost(
    state: LauncherState,
    def: WidgetDef,
    defPos: Pair<Float, Float>,
    maxW: Int,
    maxH: Int,
    moving: Boolean
) {
    val store = state.widgets
    val cfg = store.cfg(def.id)
    val density = LocalDensity.current
    val theme = LocalTheme.current
    val unit = density.density
    var measured by remember { mutableStateOf(IntSize.Zero) }
    val limitX = (maxW - measured.width).coerceAtLeast(0).toFloat()
    val limitY = (maxH - measured.height).coerceAtLeast(0).toFloat()

    fun nowX(): Float = ((if (cfg.x >= 0f) cfg.x else defPos.first) * unit).coerceIn(0f, limitX)

    fun nowY(): Float = ((if (cfg.y >= 0f) cfg.y else defPos.second) * unit).coerceIn(0f, limitY)

    val baseLook = WidgetLooks[cfg.look]
    val bare = Zen.widgetBare
    val look = if (bare) bareLook(baseLook, theme) else baseLook
    val accent = WidgetAccents.getOrNull(cfg.accent) ?: baseLook.accent

    Box(
        Modifier
            .offset { IntOffset(nowX().roundToInt(), nowY().roundToInt()) }
            .onSizeChanged { measured = it }
            .then(
                if (moving) {
                    Modifier.border(1.5.dp, theme.accent, RoundedCornerShape((look.radius + 4).dp))
                } else {
                    Modifier
                }
            )
    ) {
        // Size: card ke andar ka density badal dete hain, to dp aur sp dono ek saath scale hote hain.
        CompositionLocalProvider(
            LocalDensity provides Density(density.density * cfg.scale, density.fontScale * cfg.scale)
        ) {
            val small = def.w <= 90
            Box(
                Modifier
                    .size(width = def.w.dp, height = def.h.dp)
                    .then(
                        if (bare) {
                            Modifier
                        } else {
                            Modifier
                                .clip(RoundedCornerShape(look.radius.dp))
                                .background(Brush.verticalGradient(listOf(look.top, look.bottom)))
                                .border(1.dp, look.border, RoundedCornerShape(look.radius.dp))
                        }
                    )
                    .pointerInput(moving) {
                        if (!moving) detectTapGestures(onLongPress = { state.startWidgetMove() })
                    }
                    .padding(if (small) 12.dp else 14.dp)
            ) {
                WidgetBody(state, def, look, accent, moving)
            }
        }
        if (moving) {
            // Upar ki parat: ungli se khiskane ke liye (neeche ke tap / long-press ko dhak leti hai).
            Box(
                Modifier
                    .matchParentSize()
                    .pointerInput(maxW, maxH, measured) {
                        detectDragGestures(
                            onDragEnd = { cfg.savePos() },
                            onDragCancel = { cfg.savePos() }
                        ) { change, amount ->
                            change.consume()
                            cfg.moveTo(
                                (nowX() + amount.x).coerceIn(0f, limitX) / unit,
                                (nowY() + amount.y).coerceIn(0f, limitY) / unit
                            )
                        }
                    }
            )
        }
    }
}

@Composable
private fun BoxScope.WidgetBody(
    state: LauncherState,
    def: WidgetDef,
    look: WidgetLook,
    accent: Color,
    moving: Boolean
) {
    val store = state.widgets
    when (def.id) {
        "clock" -> ClockWidget(look, accent, moving) { state.startWidgetMove() }
        "focus" -> FocusWidget(store, look, accent, moving)
        "stats" -> StatsWidget(look, accent, moving)
        "weather" -> WeatherWidget(state, look, accent, moving)
        "music" -> MusicWidget(look, accent, moving)
        "calendar" -> CalendarWidget(look, accent, moving)
        "battery" -> BatteryWidget(look, accent)
        "ring" -> RingWidget(look, accent)
        "steps" -> StepsWidget(store, look, accent, moving) { state.startWidgetMove() }
        "checklist" -> ChecklistWidget(store, look, accent, moving)
        "shortcut" -> ShortcutWidget(state, look, accent, moving)
    }
}

// ------------------------------------------------------------------ chhote tukde

@Composable
private fun WT(
    text: String,
    size: Float,
    color: Color,
    weight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier,
    strike: Boolean = false,
    spacing: Float = 0f,
    maxLines: Int = 1
) {
    MistText(
        text = text,
        modifier = modifier,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        style = TextStyle(
            color = color,
            fontSize = size.sp,
            fontWeight = weight,
            letterSpacing = spacing.sp,
            textDecoration = if (strike) TextDecoration.LineThrough else TextDecoration.None,
            shadow = if (Zen.widgetBare) LocalTheme.current.shadow else null
        )
    )
}

/** Chhota label: Mono design mein bade akshar. */
@Composable
private fun WLabel(text: String, look: WidgetLook, modifier: Modifier = Modifier) {
    WT(
        text = if (look.caps) text.uppercase() else text,
        size = 11f,
        color = look.dim,
        weight = FontWeight.Medium,
        modifier = modifier,
        spacing = if (look.caps) 1f else 0f
    )
}

@Composable
private fun Ring(
    progress: Float,
    accent: Color,
    track: Color,
    stroke: Dp,
    modifier: Modifier,
    content: @Composable BoxScope.() -> Unit = {}
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val sw = stroke.toPx()
            val inset = sw / 2f
            val arcSize = Size(size.width - sw, size.height - sw)
            drawArc(
                color = track,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = sw)
            )
            val sweep = 360f * progress.coerceIn(0f, 1f)
            if (sweep > 0.5f) {
                drawArc(
                    color = accent,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = sw, cap = StrokeCap.Round)
                )
            }
        }
        content()
    }
}

@Composable
private fun Bar(progress: Float, accent: Color, track: Color, modifier: Modifier = Modifier, thickness: Dp = 6.dp) {
    Box(
        modifier
            .fillMaxWidth()
            .height(thickness)
            .clip(RoundedCornerShape(thickness))
            .background(track)
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(progress.coerceIn(0.03f, 1f))
                .clip(RoundedCornerShape(thickness))
                .background(accent)
        )
    }
}

@Composable
private fun Spark(values: List<Float>, accent: Color, modifier: Modifier) {
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val top = (values.maxOrNull() ?: 1f).coerceAtLeast(0.1f)
        val step = size.width / (values.size - 1)
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = i * step
            val y = size.height - (v / top) * size.height * 0.9f - size.height * 0.05f
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path,
            color = accent,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun PillButton(
    label: String,
    look: WidgetLook,
    accent: Color,
    filled: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Pressable(onClick = { if (enabled) onClick() }, modifier = modifier) { pressed ->
        val onFill = onColorFor(accent)
        Box(
            Modifier
                .fillMaxWidth()
                .height(32.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (filled) accent else look.track)
                .alpha(if (pressed) 0.6f else 1f),
            contentAlignment = Alignment.Center
        ) {
            WT(
                text = if (look.caps) label.uppercase() else label,
                size = 12f,
                color = if (filled) onFill else look.text,
                weight = FontWeight.SemiBold,
                spacing = if (look.caps) 0.6f else 0f
            )
        }
    }
}

/** Accent ke upar likhne ke liye safed ya gehra text (jo saaf dikhe). */
private fun onColorFor(fill: Color): Color = if (fill.luminance() > 0.5f) Color(0xFF0B0F14) else Color.White

private fun openIntent(ctx: Context, action: String) {
    runCatching {
        ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

// ------------------------------------------------------------------ icons (Canvas se)

@Composable
private fun PlayIcon(color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val p = Path()
        p.moveTo(size.width * 0.28f, size.height * 0.15f)
        p.lineTo(size.width * 0.28f, size.height * 0.85f)
        p.lineTo(size.width * 0.86f, size.height * 0.5f)
        p.close()
        drawPath(p, color)
    }
}

@Composable
private fun PauseIcon(color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width * 0.2f
        drawRoundRect(color, Offset(size.width * 0.2f, size.height * 0.15f), Size(w, size.height * 0.7f), CornerRadius(2f))
        drawRoundRect(color, Offset(size.width * 0.6f, size.height * 0.15f), Size(w, size.height * 0.7f), CornerRadius(2f))
    }
}

@Composable
private fun SkipIcon(color: Color, forward: Boolean, modifier: Modifier) {
    Canvas(modifier) {
        val p = Path()
        if (forward) {
            p.moveTo(size.width * 0.18f, size.height * 0.2f)
            p.lineTo(size.width * 0.18f, size.height * 0.8f)
            p.lineTo(size.width * 0.68f, size.height * 0.5f)
            p.close()
            drawRoundRect(color, Offset(size.width * 0.74f, size.height * 0.2f), Size(size.width * 0.1f, size.height * 0.6f), CornerRadius(2f))
        } else {
            p.moveTo(size.width * 0.82f, size.height * 0.2f)
            p.lineTo(size.width * 0.82f, size.height * 0.8f)
            p.lineTo(size.width * 0.32f, size.height * 0.5f)
            p.close()
            drawRoundRect(color, Offset(size.width * 0.16f, size.height * 0.2f), Size(size.width * 0.1f, size.height * 0.6f), CornerRadius(2f))
        }
        drawPath(p, color)
    }
}

@Composable
private fun ResetIcon(color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val sw = 2.dp.toPx()
        val inset = size.width * 0.22f
        drawArc(
            color = color,
            startAngle = -60f,
            sweepAngle = 290f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(size.width - inset * 2f, size.height - inset * 2f),
            style = Stroke(width = sw, cap = StrokeCap.Round)
        )
        val a = Path()
        a.moveTo(size.width * 0.5f, size.height * 0.02f)
        a.lineTo(size.width * 0.5f, size.height * 0.36f)
        a.lineTo(size.width * 0.74f, size.height * 0.19f)
        a.close()
        drawPath(a, color)
    }
}

private fun DrawScope.drawBolt(color: Color) {
    val p = Path()
    p.moveTo(size.width * 0.58f, size.height * 0.08f)
    p.lineTo(size.width * 0.24f, size.height * 0.56f)
    p.lineTo(size.width * 0.47f, size.height * 0.56f)
    p.lineTo(size.width * 0.40f, size.height * 0.92f)
    p.lineTo(size.width * 0.76f, size.height * 0.42f)
    p.lineTo(size.width * 0.53f, size.height * 0.42f)
    p.close()
    drawPath(p, color)
}

private fun DrawScope.drawCloud(color: Color, left: Float, top: Float, w: Float, h: Float) {
    drawRoundRect(color, Offset(left, top + h * 0.45f), Size(w, h * 0.55f), CornerRadius(h * 0.27f))
    drawCircle(color, h * 0.32f, Offset(left + w * 0.32f, top + h * 0.5f))
    drawCircle(color, h * 0.42f, Offset(left + w * 0.62f, top + h * 0.42f))
}

@Composable
private fun WeatherIcon(kind: WeatherKind, accent: Color, soft: Color, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        when (kind) {
            WeatherKind.SUN -> {
                drawCircle(accent, w * 0.2f, Offset(w * 0.5f, h * 0.5f))
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    val x1 = w * 0.5f + cos(a).toFloat() * w * 0.32f
                    val y1 = h * 0.5f + sin(a).toFloat() * h * 0.32f
                    val x2 = w * 0.5f + cos(a).toFloat() * w * 0.45f
                    val y2 = h * 0.5f + sin(a).toFloat() * h * 0.45f
                    drawLine(accent, Offset(x1, y1), Offset(x2, y2), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                }
            }
            WeatherKind.PARTLY -> {
                drawCircle(accent, w * 0.16f, Offset(w * 0.34f, h * 0.34f))
                drawCloud(soft, w * 0.12f, h * 0.3f, w * 0.78f, h * 0.55f)
            }
            WeatherKind.CLOUD -> drawCloud(soft, w * 0.08f, h * 0.2f, w * 0.84f, h * 0.6f)
            WeatherKind.FOG -> {
                for (i in 0 until 3) {
                    val y = h * (0.3f + i * 0.2f)
                    drawLine(soft, Offset(w * 0.15f, y), Offset(w * 0.85f, y), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                }
            }
            WeatherKind.RAIN -> {
                drawCloud(soft, w * 0.08f, h * 0.05f, w * 0.84f, h * 0.55f)
                for (i in 0 until 3) {
                    val x = w * (0.28f + i * 0.22f)
                    drawLine(accent, Offset(x, h * 0.7f), Offset(x - w * 0.05f, h * 0.9f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                }
            }
            WeatherKind.SNOW -> {
                drawCloud(soft, w * 0.08f, h * 0.05f, w * 0.84f, h * 0.55f)
                for (i in 0 until 3) {
                    drawCircle(accent, w * 0.05f, Offset(w * (0.3f + i * 0.2f), h * (0.78f + (i % 2) * 0.08f)))
                }
            }
            WeatherKind.STORM -> {
                drawCloud(soft, w * 0.08f, h * 0.05f, w * 0.84f, h * 0.55f)
                val p = Path()
                p.moveTo(w * 0.55f, h * 0.55f)
                p.lineTo(w * 0.38f, h * 0.8f)
                p.lineTo(w * 0.52f, h * 0.8f)
                p.lineTo(w * 0.44f, h * 1.0f)
                p.lineTo(w * 0.68f, h * 0.7f)
                p.lineTo(w * 0.54f, h * 0.7f)
                p.close()
                drawPath(p, accent)
            }
        }
    }
}

// ------------------------------------------------------------------ 1. Clock

@Composable
private fun BoxScope.ClockWidget(look: WidgetLook, accent: Color, moving: Boolean, onLong: () -> Unit) {
    val ctx = LocalContext.current
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(focused) {
        while (focused) {
            now = System.currentTimeMillis()
            delay(5000)
        }
    }
    val is24 = DateFormat.is24HourFormat(ctx)
    val time = remember(now / 60000L, is24) {
        SimpleDateFormat(if (is24) "HH:mm" else "h:mm", Locale.getDefault()).format(Date(now))
    }
    val date = remember(now / 3600000L) {
        SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(Date(now))
    }
    val parts = time.split(":")
    Pressable(
        onClick = { if (!moving) Actions.openClock(ctx) },
        modifier = Modifier.fillMaxSize(),
        onLongClick = if (moving) null else onLong
    ) {
        Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WT(parts[0], 52f, look.text, FontWeight.Bold)
                WT(":", 52f, look.dim, FontWeight.Bold)
                WT(parts.getOrElse(1) { "00" }, 52f, look.dim, FontWeight.Bold)
            }
            WT(
                text = if (look.caps) date.uppercase() else date,
                size = 13f,
                color = look.text,
                weight = FontWeight.Medium,
                spacing = if (look.caps) 0.8f else 0f
            )
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .width(36.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(accent)
            )
        }
    }
}

// ------------------------------------------------------------------ 2. Focus timer

@Composable
private fun BoxScope.FocusWidget(store: WidgetStore, look: WidgetLook, accent: Color, moving: Boolean) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var finished by remember { mutableStateOf(false) }
    LaunchedEffect(store.focusRunning) {
        now = System.currentTimeMillis()
        while (store.focusRunning) {
            delay(500)
            now = System.currentTimeMillis()
            if (WidgetMath.focusRemaining(true, store.focusEndAt, 0L, now) <= 0L) {
                store.focusResetTimer()
                finished = true
            }
        }
    }
    val total = store.focusMinutes * 60_000L
    val remaining = WidgetMath.focusRemaining(store.focusRunning, store.focusEndAt, store.focusLeft, now)
    val fresh = !store.focusRunning && remaining >= total
    val progress = if (total > 0L) remaining.toFloat() / total.toFloat() else 0f

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        WLabel("Focus timer", look)
        Spacer(Modifier.height(8.dp))
        Ring(progress, accent, look.track, 7.dp, Modifier.size(104.dp)) {
            WT(WidgetMath.mmss(remaining), 24f, look.text, FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        WT(
            text = if (finished && fresh) "Session done" else store.focusLabel.ifBlank { "Focus" },
            size = 12f,
            color = look.dim
        )
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PillButton(
                label = when {
                    store.focusRunning -> "Pause"
                    fresh -> "Start focus"
                    else -> "Resume"
                },
                look = look,
                accent = accent,
                filled = true,
                enabled = !moving,
                modifier = Modifier.weight(1f)
            ) {
                finished = false
                if (store.focusRunning) store.focusPause(System.currentTimeMillis())
                else store.focusStart(System.currentTimeMillis())
            }
            Spacer(Modifier.width(8.dp))
            Pressable(onClick = { if (!moving) { finished = false; store.focusResetTimer() } }) { pressed ->
                Box(
                    Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(look.track)
                        .alpha(if (pressed) 0.6f else 1f),
                    contentAlignment = Alignment.Center
                ) {
                    ResetIcon(look.text, Modifier.size(18.dp))
                }
            }
        }
    }
}

// ------------------------------------------------------------------ 3. Live stats

@Composable
private fun BoxScope.StatsWidget(look: WidgetLook, accent: Color, moving: Boolean) {
    val ctx = LocalContext.current
    var bat by remember { mutableStateOf(WidgetData.battery(ctx)) }
    var mem by remember { mutableStateOf(WidgetData.memory(ctx)) }
    var storage by remember { mutableStateOf(WidgetData.storageUsedPct()) }
    var down by remember { mutableStateOf(0f) }
    var up by remember { mutableStateOf(0f) }
    var downHist by remember { mutableStateOf(emptyList<Float>()) }
    var upHist by remember { mutableStateOf(emptyList<Float>()) }
    var memHist by remember { mutableStateOf(emptyList<Float>()) }

    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(focused) {
        var prevRx = WidgetData.rxBytes()
        var prevTx = WidgetData.txBytes()
        var prevT = SystemClock.elapsedRealtime()
        var tick = 0
        while (focused) {
            delay(1000)
            val t = SystemClock.elapsedRealtime()
            val rx = WidgetData.rxBytes()
            val tx = WidgetData.txBytes()
            val d = WidgetMath.speedMbps(prevRx, rx, t - prevT)
            val u = WidgetMath.speedMbps(prevTx, tx, t - prevT)
            prevRx = rx
            prevTx = tx
            prevT = t
            down = d
            up = u
            downHist = WidgetMath.push(downHist, d, 24)
            upHist = WidgetMath.push(upHist, u, 24)
            if (tick % 3 == 0) {
                mem = WidgetData.memory(ctx)
                memHist = WidgetMath.push(memHist, mem.usedGb, 24)
            }
            if (tick % 5 == 0) {
                bat = WidgetData.battery(ctx)
                storage = WidgetData.storageUsedPct()
            }
            tick++
        }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        WLabel("Live stats", look)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                WLabel("Temp", look)
                WT(String.format(Locale.US, "%.0f\u00B0C", bat.tempC), 15f, look.text, FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                Bar((bat.tempC / 60f), accent, look.track, thickness = 3.dp)
            }
            Column(Modifier.weight(1f)) {
                WLabel("Storage", look)
                WT("$storage%", 15f, look.text, FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                Bar(storage / 100f, accent, look.track, thickness = 3.dp)
            }
        }
        StatLine("RAM", String.format(Locale.US, "%.1f/%.0f GB", mem.usedGb, mem.totalGb), memHist, look, accent)
        StatLine("Down", String.format(Locale.US, "%.1f Mbps", down), downHist, look, accent)
        StatLine("Up", String.format(Locale.US, "%.1f Mbps", up), upHist, look, accent)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PillButton("Wi-Fi", look, accent, false, !moving, Modifier.weight(1f)) {
                openIntent(ctx, Settings.ACTION_WIFI_SETTINGS)
            }
            PillButton("Battery", look, accent, false, !moving, Modifier.weight(1f)) {
                openIntent(ctx, Intent.ACTION_POWER_USAGE_SUMMARY)
            }
        }
    }
}

@Composable
private fun StatLine(label: String, value: String, history: List<Float>, look: WidgetLook, accent: Color) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            WLabel(label, look)
            WT(value, 13f, look.text, FontWeight.SemiBold)
        }
        Spark(history, accent, Modifier.width(44.dp).height(22.dp))
    }
}

// ------------------------------------------------------------------ 4. Weather

@Composable
private fun BoxScope.WeatherWidget(state: LauncherState, look: WidgetLook, accent: Color, moving: Boolean) {
    val store = state.widgets
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(store.weatherCity, store.weatherF, focused) {
        if (store.weatherCity.isBlank()) return@LaunchedEffect
        while (focused) {
            val w = store.weather
            if (w == null || System.currentTimeMillis() - w.at > 30L * 60L * 1000L) {
                val fresh = WidgetData.fetchWeather(store.weatherCity, store.weatherF)
                if (fresh != null) store.saveWeather(fresh)
            }
            delay(5L * 60L * 1000L)
        }
    }
    val w = store.weather
    Pressable(
        onClick = { if (!moving) state.openWidgetSettings("weather") },
        modifier = Modifier.fillMaxSize(),
        onLongClick = if (moving) null else ({ state.startWidgetMove() })
    ) {
        if (store.weatherCity.isBlank()) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                WT("Set a city", 15f, look.text, FontWeight.SemiBold)
                WT("Tap to open settings", 11f, look.dim)
            }
        } else if (w == null) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                WT(store.weatherCity, 14f, look.text, FontWeight.SemiBold)
                WT("Loading weather\u2026", 11f, look.dim)
            }
        } else {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                WeatherIcon(WidgetMath.weatherKind(w.code), accent, look.dim, Modifier.size(40.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    WT("${w.temp.roundToInt()}\u00B0${if (store.weatherF) "F" else "C"}", 26f, look.text, FontWeight.Bold)
                    WT(w.city, 12f, look.dim)
                    WT(WidgetMath.weatherText(w.code), 11f, look.dim)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ 5. Music player

@Composable
private fun BoxScope.MusicWidget(look: WidgetLook, accent: Color, moving: Boolean) {
    val ctx = LocalContext.current
    var access by remember { mutableStateOf(WidgetData.hasMediaAccess(ctx)) }
    var info by remember { mutableStateOf<MediaInfo?>(null) }
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(focused) {
        while (focused) {
            access = WidgetData.hasMediaAccess(ctx)
            info = if (access) WidgetData.readMedia(ctx) else null
            delay(1000)
        }
    }
    val current = info
    if (!access) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                WT("Music player", 14f, look.text, FontWeight.SemiBold)
                WT("Needs notification access", 11f, look.dim)
            }
            Spacer(Modifier.width(8.dp))
            PillButton("Allow", look, accent, true, !moving, Modifier.width(76.dp)) {
                openIntent(ctx, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            }
        }
        return
    }
    if (current == null) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            WT("Music player", 14f, look.text, FontWeight.SemiBold)
            WT("Nothing playing", 12f, look.dim)
        }
        return
    }
    val art = current.art
    val image = remember(art) { art?.asImageBitmap() }
    val frac = if (current.durMs > 0L) (current.posMs.toFloat() / current.durMs.toFloat()) else 0f
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(68.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(look.track),
            contentAlignment = Alignment.Center
        ) {
            if (image != null) {
                Image(
                    bitmap = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                WT("\u266A", 28f, accent, FontWeight.Bold)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.SpaceBetween) {
            WT(current.title.ifBlank { "Unknown" }, 14f, look.text, FontWeight.SemiBold)
            WT(current.artist, 12f, look.dim)
            Spacer(Modifier.height(4.dp))
            Bar(frac, accent, look.track, thickness = 4.dp)
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Pressable(onClick = { if (!moving) runCatching { current.controller.transportControls.skipToPrevious() } }) {
                    SkipIcon(look.text, false, Modifier.size(24.dp))
                }
                Pressable(onClick = {
                    if (!moving) runCatching {
                        if (current.playing) current.controller.transportControls.pause()
                        else current.controller.transportControls.play()
                    }
                }) {
                    Box(
                        Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(accent),
                        contentAlignment = Alignment.Center
                    ) {
                        val onFill = onColorFor(accent)
                        if (current.playing) PauseIcon(onFill, Modifier.size(16.dp)) else PlayIcon(onFill, Modifier.size(16.dp))
                    }
                }
                Pressable(onClick = { if (!moving) runCatching { current.controller.transportControls.skipToNext() } }) {
                    SkipIcon(look.text, true, Modifier.size(24.dp))
                }
            }
        }
    }
}

// ------------------------------------------------------------------ 6. Calendar

@Composable
private fun BoxScope.CalendarWidget(look: WidgetLook, accent: Color, moving: Boolean) {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(WidgetData.hasCalendar(ctx)) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
    }
    var events by remember { mutableStateOf<List<EventItem>>(emptyList()) }
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(granted, focused) {
        while (granted && focused) {
            events = withContext(Dispatchers.IO) { WidgetData.readEvents(ctx, 2) }
            delay(5L * 60L * 1000L)
        }
    }
    val now = remember { System.currentTimeMillis() }
    val header = remember(now / 3600000L) {
        SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(now))
    }
    val colors = listOf(accent, Color(0xFFFFB020))
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        WT(
            text = if (look.caps) header.uppercase() else header,
            size = 17f,
            color = look.text,
            weight = FontWeight.Bold,
            spacing = if (look.caps) 0.8f else 0f
        )
        if (!granted) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                WT("See your next events here", 12f, look.dim, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                PillButton("Allow", look, accent, true, !moving, Modifier.width(84.dp)) {
                    request.launch(Manifest.permission.READ_CALENDAR)
                }
            }
        } else if (events.isEmpty()) {
            WT("No events in the next 2 days", 12f, look.dim)
        } else {
            events.forEachIndexed { i, ev ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .width(3.dp)
                            .height(28.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(colors[i % colors.size])
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        WT(eventTime(ctx, ev), 11f, look.dim)
                        WT(ev.title, 13f, look.text, FontWeight.Medium)
                    }
                }
            }
        }
    }
}

private fun eventTime(ctx: Context, ev: EventItem): String {
    if (ev.allDay) return "All day"
    val clock = DateFormat.getTimeFormat(ctx).format(Date(ev.begin))
    val today = Calendar.getInstance()
    val day = Calendar.getInstance()
    day.timeInMillis = ev.begin
    return when {
        WidgetMath.dayKey(day) == WidgetMath.dayKey(today) -> clock
        else -> SimpleDateFormat("EEE", Locale.getDefault()).format(Date(ev.begin)) + " " + clock
    }
}

// ------------------------------------------------------------------ 7. Battery (bar) + 8. Battery ring

@Composable
private fun BoxScope.BatteryWidget(look: WidgetLook, accent: Color) {
    val ctx = LocalContext.current
    var bat by remember { mutableStateOf(WidgetData.battery(ctx)) }
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(focused) {
        while (focused) {
            bat = WidgetData.battery(ctx)
            delay(15000)
        }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        WLabel(if (bat.charging) "Charging" else "Battery", look)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            WT("${bat.level}%", 28f, look.text, FontWeight.Bold, Modifier.weight(1f))
            Canvas(Modifier.size(width = 36.dp, height = 18.dp)) {
                val sw = 2.dp.toPx()
                val nub = 3.dp.toPx()
                val bodyW = size.width - nub
                drawRoundRect(
                    color = look.dim,
                    topLeft = Offset(sw / 2f, sw / 2f),
                    size = Size(bodyW - sw, size.height - sw),
                    cornerRadius = CornerRadius(4.dp.toPx()),
                    style = Stroke(width = sw)
                )
                val fill = (bodyW - sw * 4f) * (bat.level / 100f)
                if (fill > 0f) {
                    drawRoundRect(
                        color = accent,
                        topLeft = Offset(sw * 2f, sw * 2f),
                        size = Size(fill, size.height - sw * 4f),
                        cornerRadius = CornerRadius(2.dp.toPx())
                    )
                }
                drawRoundRect(
                    color = look.dim,
                    topLeft = Offset(bodyW, size.height * 0.3f),
                    size = Size(nub, size.height * 0.4f),
                    cornerRadius = CornerRadius(1.dp.toPx())
                )
            }
        }
    }
}

@Composable
private fun BoxScope.RingWidget(look: WidgetLook, accent: Color) {
    val ctx = LocalContext.current
    var bat by remember { mutableStateOf(WidgetData.battery(ctx)) }
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(focused) {
        while (focused) {
            bat = WidgetData.battery(ctx)
            delay(15000)
        }
    }
    Ring(bat.level / 100f, accent, look.track, 5.dp, Modifier.fillMaxSize()) {
        if (bat.charging) {
            Canvas(Modifier.size(22.dp)) { drawBolt(accent) }
        } else {
            WT("${bat.level}", 17f, look.text, FontWeight.Bold)
        }
    }
}

// ------------------------------------------------------------------ 9. Steps

@Composable
private fun BoxScope.StepsWidget(store: WidgetStore, look: WidgetLook, accent: Color, moving: Boolean, onLong: () -> Unit) {
    val ctx = LocalContext.current
    val sm = remember { ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager }
    val sensor = remember { sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) }
    var granted by remember { mutableStateOf(WidgetData.hasStepPermission(ctx)) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
    }
    DisposableEffect(granted) {
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                store.onStepCounter(event.values[0].toLong(), WidgetMath.dayKey(Calendar.getInstance()))
            }

            override fun onAccuracyChanged(s: Sensor?, accuracy: Int) {}
        }
        if (granted && sensor != null) {
            sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        }
        onDispose { sm.unregisterListener(listener) }
    }
    val steps = store.stepsToday
    Pressable(
        onClick = {
            if (!moving && !granted && sensor != null) request.launch(Manifest.permission.ACTIVITY_RECOGNITION)
        },
        modifier = Modifier.fillMaxSize(),
        onLongClick = if (moving) null else onLong
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            WLabel("Steps", look)
            if (sensor == null) {
                WT("No step sensor on this phone", 12f, look.dim, maxLines = 2)
            } else if (!granted) {
                WT("Tap to allow step counting", 12f, look.dim, maxLines = 2)
            } else {
                Bar(steps.toFloat() / store.stepGoal.toFloat(), accent, look.track, thickness = 6.dp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center
                    ) {
                        WT("S", 12f, accent, FontWeight.Bold)
                    }
                    Spacer(Modifier.width(8.dp))
                    Column {
                        WT(String.format(Locale.US, "%,d", steps), 20f, look.text, FontWeight.Bold)
                        WT("of " + String.format(Locale.US, "%,d", store.stepGoal), 10f, look.dim)
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ 10. Checklist

@Composable
private fun BoxScope.ChecklistWidget(store: WidgetStore, look: WidgetLook, accent: Color, moving: Boolean) {
    var adding by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(adding) {
        if (adding) runCatching { focus.requestFocus() }
    }
    fun commit() {
        store.checkAdd(draft)
        draft = ""
        adding = false
    }

    val items = store.checklist
    Column(Modifier.fillMaxSize()) {
        WLabel("Focus checklist", look)
        Spacer(Modifier.height(6.dp))
        items.take(4).forEachIndexed { index, item ->
            Pressable(
                onClick = { if (!moving) store.checkToggle(index) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(26.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (item.done) look.track else accent)
                    )
                    Spacer(Modifier.width(10.dp))
                    WT(
                        text = item.text,
                        size = 14f,
                        color = if (item.done) look.dim else look.text,
                        weight = FontWeight.Medium,
                        strike = item.done
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        if (adding && !moving) {
            BasicTextField(
                value = draft,
                onValueChange = { draft = it.take(60) },
                singleLine = true,
                textStyle = TextStyle(color = look.text, fontSize = 14.sp),
                cursorBrush = SolidColor(accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { commit() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus),
                decorationBox = { inner ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(30.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(look.track)
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (draft.isEmpty()) WT("New task", 13f, look.dim)
                        inner()
                    }
                }
            )
        } else {
            Pressable(
                onClick = { if (!moving) adding = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                WT(
                    text = if (items.size >= WidgetStore.MAX_TASKS) "List is full" else "+ Add task",
                    size = 13f,
                    color = accent,
                    weight = FontWeight.SemiBold,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }
        }
    }
}

// ------------------------------------------------------------------ 11. Settings tile

@Composable
private fun BoxScope.ShortcutWidget(state: LauncherState, look: WidgetLook, accent: Color, moving: Boolean) {
    Pressable(
        onClick = { if (!moving) state.openSettings() },
        modifier = Modifier.fillMaxSize(),
        onLongClick = if (moving) null else ({ state.startWidgetMove() })
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(40.dp)) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val ring = size.width * 0.2f
                drawCircle(accent, ring, c, style = Stroke(width = 4.dp.toPx()))
                for (i in 0 until 8) {
                    rotate(degrees = i * 45f, pivot = c) {
                        drawRoundRect(
                            color = accent,
                            topLeft = Offset(c.x - 2.5.dp.toPx(), c.y - size.height * 0.46f),
                            size = Size(5.dp.toPx(), size.height * 0.16f),
                            cornerRadius = CornerRadius(1.5.dp.toPx())
                        )
                    }
                }
            }
        }
    }
}
