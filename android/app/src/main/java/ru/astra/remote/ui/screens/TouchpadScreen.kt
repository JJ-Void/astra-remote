package ru.astra.remote.ui.screens

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.ThreeDRotation
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ru.astra.remote.AppViewModel
import ru.astra.remote.data.ScrollMode
import ru.astra.remote.ui.components.PadKey
import ru.astra.remote.ui.components.Segmented
import ru.astra.remote.ui.theme.Brand
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

private const val NOTCH = 120f

/** Converts finger deltas into pointer / wheel units and talks to the client. */
private class PadEngine(val vm: AppViewModel, val density: Float) {
    private var scrollTickAcc = 0f

    fun move(deltaPx: Offset, dtMs: Long) {
        val p = vm.prefs
        val dx = deltaPx.x / density
        val dy = deltaPx.y / density
        val dist = sqrt(dx * dx + dy * dy)
        val speed = if (dtMs > 0) dist / dtMs else 0f // dp per ms
        val gain = 1.25f * p.sensitivity * (1f + p.acceleration * min(max(speed - 0.15f, 0f), 3.5f) * 1.6f)
        vm.client.move(dx * gain, dy * gain)
    }

    /** [deltaPx] — finger movement; converts to wheel units according to the scroll mode. */
    fun scroll(deltaPx: Offset, mode: ScrollMode = vm.prefs.scrollMode) {
        val p = vm.prefs
        val k = 4.2f * p.scrollSpeed / density
        val sign = if (p.naturalScroll) 1f else -1f
        var v = deltaPx.y * k * sign
        var h = -deltaPx.x * k * sign
        when (mode) {
            ScrollMode.Vertical -> h = 0f
            ScrollMode.Horizontal -> v = 0f
            ScrollMode.Free -> {}
        }
        if (v == 0f && h == 0f) return
        vm.client.scroll(v, h)
        scrollTickAcc += abs(v) + abs(h)
        if (scrollTickAcc >= NOTCH) {
            scrollTickAcc %= NOTCH
            vm.haptics.tick()
        }
    }
}

@Composable
fun TouchpadScreen(vm: AppViewModel) {
    val density = LocalDensity.current.density
    val engine = remember(vm, density) { PadEngine(vm, density) }
    val prefs = vm.prefs
    var air by remember { mutableStateOf(false) }
    var fingerDown by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }

    AirMouse(enabled = air, vm = vm, gate = { !prefs.airHoldToMove || fingerDown })

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Segmented(
                options = listOf(ScrollMode.Vertical, ScrollMode.Horizontal, ScrollMode.Free),
                selected = prefs.scrollMode,
                onSelect = { prefs.scrollMode = it; vm.haptics.tick() },
                modifier = Modifier.weight(1f),
            ) { mode, sel ->
                val icon = when (mode) {
                    ScrollMode.Vertical -> Icons.Rounded.SwapVert
                    ScrollMode.Horizontal -> Icons.Rounded.SwapHoriz
                    ScrollMode.Free -> Icons.Rounded.OpenWith
                }
                Icon(icon, contentDescription = null, tint = if (sel) Brand.Graphite else Brand.Grey, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(8.dp))
            PadKey(
                icon = Icons.Rounded.ThreeDRotation, label = "Аэро", active = air, height = 48.dp, radius = 16.dp,
                modifier = Modifier.width(104.dp),
                onClick = { air = !air; vm.haptics.click() },
            )
        }
        Spacer(Modifier.height(12.dp))

        val surface by animateColorAsState(if (dragging) Brand.Surface else Brand.Dark, label = "pad")
        Row(Modifier.weight(1f).fillMaxWidth()) {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(28.dp))
                    .background(surface)
                    .border(1.dp, if (air) Brand.Accent.copy(alpha = 0.5f) else Brand.Line.copy(alpha = 0.6f), RoundedCornerShape(28.dp))
                    .touchpadGestures(
                        engine = engine, vm = vm,
                        onFinger = { fingerDown = it },
                        onDrag = { dragging = it },
                    ),
            ) {
                DotGrid()
                Column(
                    Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        if (air) Icons.Rounded.ThreeDRotation else Icons.Rounded.TouchApp, null,
                        tint = Brand.Line, modifier = Modifier.size(40.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (air) "Наклоняйте телефон — курсор следует.\nТап — клик" +
                            (if (prefs.airHoldToMove) " · держите палец, чтобы двигать" else "")
                        else "Тап — клик · два пальца — скролл и правый клик\nУдерживайте палец, чтобы перетаскивать",
                        color = Brand.GreyDim, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                    )
                }
                if (dragging) {
                    Text(
                        "Перетаскивание", style = MaterialTheme.typography.labelMedium, color = Brand.Graphite,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp)
                            .clip(RoundedCornerShape(10.dp)).background(Brand.Accent).padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            if (prefs.scrollMode == ScrollMode.Vertical) {
                Spacer(Modifier.width(10.dp))
                ScrollStrip(vertical = true, engine = engine, modifier = Modifier.width(52.dp).fillMaxHeight())
            }
        }
        if (prefs.scrollMode == ScrollMode.Horizontal) {
            Spacer(Modifier.height(10.dp))
            ScrollStrip(vertical = false, engine = engine, modifier = Modifier.fillMaxWidth().height(52.dp))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PadKey(Modifier.weight(2f), label = "Левая", height = 64.dp,
                onPress = { vm.client.down('l'); vm.haptics.click() }, onRelease = { vm.client.up('l') })
            PadKey(Modifier.weight(1f), icon = Icons.Rounded.Mouse, height = 64.dp,
                onPress = { vm.client.down('m'); vm.haptics.click() }, onRelease = { vm.client.up('m') })
            PadKey(Modifier.weight(2f), label = "Правая", height = 64.dp,
                onPress = { vm.client.down('r'); vm.haptics.click() }, onRelease = { vm.client.up('r') })
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun DotGrid() {
    Canvas(Modifier.fillMaxSize()) {
        val step = 22.dp.toPx()
        val r = 1.1.dp.toPx()
        var y = step
        while (y < size.height) {
            var x = step
            while (x < size.width) {
                drawCircle(Brand.Line.copy(alpha = 0.55f), r, Offset(x, y))
                x += step
            }
            y += step
        }
    }
}

@Composable
private fun ScrollStrip(vertical: Boolean, engine: PadEngine, modifier: Modifier) {
    var active by remember { mutableStateOf(false) }
    var offset by remember { mutableFloatStateOf(0f) }
    val bg by animateColorAsState(if (active) Brand.Surface else Brand.Dark, label = "strip")
    Box(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .pointerInput(vertical) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    active = true
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull() ?: break
                        if (!c.pressed) break
                        val d = c.position - c.previousPosition
                        engine.scroll(d, if (vertical) ScrollMode.Vertical else ScrollMode.Horizontal)
                        offset += if (vertical) d.y else d.x
                        c.consume()
                    }
                    active = false
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val step = 14.dp.toPx()
            val len = if (vertical) size.height else size.width
            val shift = ((offset % step) + step) % step
            var p = shift
            while (p < len) {
                if (vertical) drawLine(Brand.Line, Offset(size.width * 0.3f, p), Offset(size.width * 0.7f, p), 1.5.dp.toPx())
                else drawLine(Brand.Line, Offset(p, size.height * 0.3f), Offset(p, size.height * 0.7f), 1.5.dp.toPx())
                p += step
            }
        }
    }
}

/**
 * Multi-touch gesture recognizer:
 *  1 finger move → pointer, tap → left click, long-press + move → drag,
 *  2 fingers move → scroll, 2-finger tap → right click, 3-finger tap → middle click.
 */
private fun Modifier.touchpadGestures(
    engine: PadEngine,
    vm: AppViewModel,
    onFinger: (Boolean) -> Unit,
    onDrag: (Boolean) -> Unit,
): Modifier = pointerInput(engine) {
    val slop = viewConfiguration.touchSlop
    val longPress = viewConfiguration.longPressTimeoutMillis
    awaitEachGesture {
        val first = awaitFirstDown(requireUnconsumed = false)
        onFinger(true)
        val startTime = SystemClock.uptimeMillis()
        var maxPointers = 1
        var travel = 0f
        var moved = false
        var dragging = false
        var lastTime = first.uptimeMillis
        var multiTravel = 0f

        while (true) {
            val canLongPress = !moved && !dragging && maxPointers == 1
            val event = if (canLongPress) {
                val remaining = longPress - (SystemClock.uptimeMillis() - startTime)
                if (remaining <= 0) null else withTimeoutOrNull(remaining) { awaitPointerEvent(PointerEventPass.Main) }
            } else awaitPointerEvent(PointerEventPass.Main)

            if (event == null) {
                // Long press without movement → start drag.
                dragging = true
                onDrag(true)
                vm.client.down('l')
                vm.haptics.heavy()
                continue
            }

            val pressed = event.changes.filter { it.pressed }
            maxPointers = max(maxPointers, pressed.size)
            if (pressed.isEmpty()) {
                event.changes.forEach { it.consume() }
                break
            }
            val now = pressed.maxOf { it.uptimeMillis }
            val dt = (now - lastTime).coerceAtLeast(1)
            lastTime = now

            if (pressed.size == 1 && maxPointers == 1) {
                val c = pressed[0]
                val d = c.position - c.previousPosition
                travel += d.getDistance()
                if (!moved && travel > slop) moved = true
                if (moved || dragging) engine.move(d, dt)
            } else if (pressed.size >= 2) {
                val prev = pressed.filter { it.previousPressed }
                if (prev.isNotEmpty()) {
                    var sx = 0f
                    var sy = 0f
                    prev.forEach { val d = it.position - it.previousPosition; sx += d.x; sy += d.y }
                    val avg = Offset(sx / prev.size, sy / prev.size)
                    multiTravel += avg.getDistance()
                    if (multiTravel > slop) moved = true
                    if (moved && pressed.size == 2) engine.scroll(avg)
                }
            }
            event.changes.forEach { it.consume() }
        }

        val duration = SystemClock.uptimeMillis() - startTime
        onFinger(false)
        if (dragging) {
            vm.client.up('l')
            onDrag(false)
        } else if (!moved && duration < 350) {
            when (maxPointers) {
                1 -> { vm.client.click('l'); vm.haptics.click() }
                2 -> { vm.client.click('r'); vm.haptics.click() }
                else -> { vm.client.click('m'); vm.haptics.click() }
            }
        }
    }
}

/** Gyroscope "air mouse": rotation rate → relative pointer movement. */
@Composable
private fun AirMouse(enabled: Boolean, vm: AppViewModel, gate: () -> Boolean) {
    val context = LocalContext.current
    val gateState by rememberUpdatedState(gate)
    DisposableEffect(enabled) {
        if (!enabled) return@DisposableEffect onDispose { }
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val gyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        if (gyro == null) {
            vm.message = "В этом телефоне нет гироскопа — аэромышь недоступна"
            return@DisposableEffect onDispose { }
        }
        var lastTs = 0L
        var accX = 0f
        var accY = 0f
        var lastSend = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                if (lastTs == 0L) { lastTs = e.timestamp; return }
                val dt = (e.timestamp - lastTs) / 1_000_000_000f
                lastTs = e.timestamp
                if (dt <= 0f || dt > 0.1f) return
                if (!gateState()) { accX = 0f; accY = 0f; return }
                val dead = 0.015f
                val gx = e.values[0].let { if (abs(it) < dead) 0f else it }
                val gz = e.values[2].let { if (abs(it) < dead) 0f else it }
                val k = 950f * vm.prefs.airSensitivity
                accX += -gz * dt * k
                accY += -gx * dt * k
                val now = SystemClock.uptimeMillis()
                if (now - lastSend >= 8 && (abs(accX) >= 0.5f || abs(accY) >= 0.5f)) {
                    vm.client.move(accX, accY)
                    accX = 0f; accY = 0f
                    lastSend = now
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        sm.registerListener(listener, gyro, 5_000)
        onDispose { sm.unregisterListener(listener) }
    }
}
