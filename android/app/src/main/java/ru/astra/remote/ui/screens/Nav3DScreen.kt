package ru.astra.remote.ui.screens

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.ViewInAr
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import ru.astra.remote.AppViewModel
import ru.astra.remote.data.Chord
import ru.astra.remote.data.NAV_PROFILES
import ru.astra.remote.data.NavProfile
import ru.astra.remote.data.navProfile
import ru.astra.remote.ui.components.Label
import ru.astra.remote.ui.theme.Brand
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sin

/** Visual twin of the model on the phone: rotation, zoom, pan nudge. */
internal class ViewState {
    var yaw by mutableFloatStateOf(0.6f)
    var pitch by mutableFloatStateOf(-0.45f)
    var zoom by mutableFloatStateOf(1f)
    var pan by mutableStateOf(Offset.Zero)
    var active by mutableStateOf<String?>(null) // "orbit" | "pan" | "zoom" | "tilt"
}

/**
 * Turns phone gestures into held mouse chords on the PC. A chord is pressed on the PC first;
 * movement made before the PC confirms it is buffered and flushed, so nothing is lost.
 */
internal class NavEngine(
    private val vm: AppViewModel,
    private val view: ViewState,
    private val profileOf: () -> NavProfile = { navProfile(vm.prefs.navProfileId) },
    /** CAD programs treat every wheel event as a full zoom step: send whole notches only. */
    private val notchZoom: Boolean = false,
) {
    private val ready = AtomicBoolean(false)
    private var chordOpen = false
    private var bufX = 0f
    private var bufY = 0f
    private val lock = Any()
    private var detent = 0f
    private var zoomAcc = 0f

    private val profile get() = profileOf()

    fun begin(kind: String) {
        end()
        val chord: Chord = if (kind == "pan") profile.pan else profile.orbit
        chordOpen = true
        ready.set(false)
        synchronized(lock) { bufX = 0f; bufY = 0f }
        view.active = kind
        vm.haptics.click()
        vm.client.chordBegin(chord.wire) {
            synchronized(lock) {
                ready.set(true)
                if (bufX != 0f || bufY != 0f) vm.client.move(bufX, bufY)
                bufX = 0f; bufY = 0f
            }
        }
    }

    /** [dxDp]/[dyDp] in dp of finger (or gyro-equivalent) travel. */
    fun drag(dxDp: Float, dyDp: Float) {
        if (!chordOpen) return
        val pan = view.active == "pan"
        val gain = if (pan) 1.6f else 2.3f * vm.prefs.orbitSensitivity
        val mx = dxDp * gain
        val my = dyDp * gain
        synchronized(lock) {
            if (ready.get()) vm.client.move(mx, my) else { bufX += mx; bufY += my }
        }
        // phone-side twin
        if (pan) view.pan = Offset((view.pan.x + dxDp).coerceIn(-60f, 60f), (view.pan.y + dyDp).coerceIn(-60f, 60f))
        else {
            view.yaw += dxDp * 0.012f
            view.pitch = (view.pitch - dyDp * 0.012f).coerceIn(-1.45f, 1.45f)
        }
        // detents: a crisp tick every ~15° of orbit / 24dp of pan
        detent += hypot(dxDp, dyDp)
        val step = if (pan) 24f else 22f
        if (detent >= step) { detent %= step; vm.haptics.tick() }
    }

    fun end() {
        if (notchZoom) zoomAcc = 0f
        if (!chordOpen) { view.active = if (view.active == "zoom") null else view.active; return }
        chordOpen = false
        vm.client.chordEnd()
        view.active = null
        view.pan = Offset.Zero
    }

    /** [factor] — pinch scale change since the last event (>1 = fingers apart = zoom in). */
    fun zoom(factor: Float) {
        if (factor <= 0f) return
        view.active = "zoom"
        val sign = if (vm.prefs.invertZoom) -1f else 1f
        if (notchZoom) {
            // ~25% pinch per notch; each notch is one crisp step with a haptic detent.
            zoomAcc += ln(factor) * 520f * sign
            while (abs(zoomAcc) >= 120f) {
                val step = if (zoomAcc > 0) 120f else -120f
                vm.client.scroll(step, 0f)
                zoomAcc -= step
                vm.haptics.tick()
            }
            view.zoom = (view.zoom * factor).coerceIn(0.45f, 2.2f)
            return
        }
        val wheel = ln(factor) * 520f * sign
        vm.client.scroll(wheel, 0f)
        view.zoom = (view.zoom * factor).coerceIn(0.45f, 2.2f)
        zoomAcc += abs(wheel)
        if (zoomAcc >= 120f) { zoomAcc %= 120f; vm.haptics.tick() }
    }

    /** Plain cursor movement (no buttons held) — used to aim the zoom centre in CAD. */
    fun pointer(dxDp: Float, dyDp: Float) {
        val g = 1.4f * vm.prefs.sensitivity
        vm.client.move(dxDp * g, dyDp * g)
    }

    fun fit() {
        val combo = profile.fit ?: return
        vm.client.key(combo)
        vm.haptics.double()
        view.zoom = 1f
    }
}

@Composable
fun Nav3DScreen(vm: AppViewModel) {
    val density = LocalDensity.current.density
    val view = remember { ViewState() }
    val engine = remember(vm) { NavEngine(vm, view) }
    val profile = navProfile(vm.prefs.navProfileId)
    var picker by remember { mutableStateOf(false) }
    var tilt by remember { mutableStateOf(false) }

    DisposableEffect(Unit) { onDispose { engine.end() } }
    TiltOrbit(enabled = tilt, vm = vm, engine = engine)

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        // Program profile + fit
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(16.dp)).background(Brand.Dark)
                    .clickable { picker = true }.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.ViewInAr, null, tint = Brand.Accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(profile.name, style = MaterialTheme.typography.titleMedium, color = Brand.Bone, maxLines = 1)
                }
                Icon(Icons.Rounded.ExpandMore, null, tint = Brand.Grey)
            }
            if (profile.fit != null) {
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(Brand.Dark).clickable { engine.fit() },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.CenterFocusStrong, "Вписать модель", tint = Brand.Bone) }
            }
        }
        Spacer(Modifier.height(10.dp))

        // Gesture surface with the phone-side twin of the model
        val border by animateColorAsState(if (view.active != null) Brand.Accent.copy(alpha = 0.7f) else Brand.Line.copy(alpha = 0.6f), label = "b")
        Box(
            Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Brand.Dark)
                .border(1.dp, border, RoundedCornerShape(28.dp))
                .navGestures(engine, density, onDoubleTap = { engine.fit() }),
        ) {
            ModelTwin(view, Modifier.fillMaxSize())
            Text(
                when (view.active) {
                    "orbit", "tilt" -> "Вращение"
                    "pan" -> "Сдвиг"
                    "zoom" -> "Масштаб"
                    else -> "1 палец — вращать · 2 пальца — сдвиг · щипок — масштаб" +
                        (if (profile.fit != null) "\nДвойной тап — вписать модель" else "")
                },
                color = if (view.active != null) Brand.AccentLight else Brand.GreyDim,
                style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 20.dp, vertical = 16.dp),
            )
            Text(
                "Курсор — над 3D-окном на ПК",
                color = Brand.GreyDim, style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.align(Alignment.TopStart).padding(16.dp),
            )
        }
        Spacer(Modifier.height(10.dp))

        // Hold-to-tilt: the phone becomes the model
        val tiltBg by animateColorAsState(if (tilt) Brand.Accent else Brand.Dark, label = "t")
        Row(
            Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(20.dp)).background(tiltBg)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        tilt = true
                        waitForUpOrCancellation()
                        tilt = false
                    }
                },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.ScreenRotation, null, tint = if (tilt) Brand.Graphite else Brand.Accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                if (tilt) "Наклоняйте и поворачивайте телефон" else "Удерживайте — вращать наклоном",
                style = MaterialTheme.typography.labelLarge, color = if (tilt) Brand.Graphite else Brand.Bone,
            )
        }
        Spacer(Modifier.height(12.dp))
    }

    if (picker) ProfilePicker(vm, onDismiss = { picker = false })
}

@Composable
private fun ProfilePicker(vm: AppViewModel, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.clip(RoundedCornerShape(28.dp)).background(Brand.Dark).padding(vertical = 20.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text("Программа", style = MaterialTheme.typography.headlineSmall, color = Brand.Bone,
                modifier = Modifier.padding(horizontal = 24.dp))
            Text("От неё зависит, какими кнопками мыши вращать и двигать вид",
                style = MaterialTheme.typography.bodySmall, color = Brand.Grey,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 12.dp))
            NAV_PROFILES.forEach { p ->
                val sel = p.id == vm.prefs.navProfileId
                Row(
                    Modifier.fillMaxWidth().clickable {
                        vm.prefs.navProfileId = p.id; vm.haptics.tick(); onDismiss()
                    }.padding(horizontal = 24.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.titleMedium, color = if (sel) Brand.AccentLight else Brand.Bone)
                        Text("Вращение: ${p.orbit.human}\nСдвиг: ${p.pan.human}",
                            style = MaterialTheme.typography.bodySmall, color = Brand.Grey)
                    }
                    if (sel) Icon(Icons.Rounded.Check, null, tint = Brand.Accent)
                }
            }
        }
    }
}

/** Wireframe cube + ground ring, rotated like the model on the PC. */
@Composable
private fun ModelTwin(view: ViewState, modifier: Modifier) {
    val panAnim by animateOffsetAsState(view.pan, spring(stiffness = Spring.StiffnessMediumLow), label = "pan")
    Canvas(modifier) {
        val c = Offset(size.width / 2f + panAnim.x * density, size.height / 2.2f + panAnim.y * density)
        val s = minOf(size.width, size.height) * 0.17f * view.zoom
        val cy = cos(view.yaw); val sy = sin(view.yaw)
        val cp = cos(view.pitch); val sp = sin(view.pitch)
        fun project(x: Float, y: Float, z: Float): Pair<Offset, Float> {
            val x1 = x * cy + z * sy
            val z1 = -x * sy + z * cy
            val y2 = y * cp - z1 * sp
            val z2 = y * sp + z1 * cp
            val f = 4.5f / (4.5f + z2)
            return Offset(c.x + x1 * f * s, c.y - y2 * f * s) to z2
        }
        // ground ring (y = -1)
        val ring = (0..48).map { i ->
            val a = i / 48f * 2f * Math.PI.toFloat()
            project(cos(a) * 1.9f, -1f, sin(a) * 1.9f).first
        }
        for (i in 0 until ring.size - 1) drawLine(Brand.Line, ring[i], ring[i + 1], 1.2.dp.toPx())
        val v = listOf(-1f, 1f)
        val pts = mutableListOf<Triple<Float, Float, Float>>()
        for (x in v) for (y in v) for (z in v) pts += Triple(x, y, z)
        val proj = pts.map { project(it.first, it.second, it.third) }
        val edges = mutableListOf<Pair<Int, Int>>()
        for (i in pts.indices) for (j in i + 1 until pts.size) {
            val a = pts[i]; val b = pts[j]
            val diff = (if (a.first != b.first) 1 else 0) + (if (a.second != b.second) 1 else 0) + (if (a.third != b.third) 1 else 0)
            if (diff == 1) edges += i to j
        }
        edges.sortedByDescending { (proj[it.first].second + proj[it.second].second) }.forEach { (i, j) ->
            val depth = (proj[i].second + proj[j].second) / 2f // -1.7 (near) .. 1.7 (far)
            val alpha = (0.95f - (depth + 1.7f) / 3.4f * 0.7f).coerceIn(0.2f, 1f)
            drawLine(Brand.Accent.copy(alpha = alpha), proj[i].first, proj[j].first, 2.2.dp.toPx(), cap = StrokeCap.Round)
        }
        // vertices
        proj.forEach { (p, z) ->
            drawCircle(Brand.AccentLight.copy(alpha = (0.9f - (z + 1.7f) / 3.4f * 0.6f).coerceIn(0.2f, 1f)), 3.dp.toPx(), p)
        }
        drawCircle(Brand.Line, 3.dp.toPx(), c, style = Stroke(1.dp.toPx()))
    }
}

/**
 *  1 finger → orbit, 2 fingers → pan or pinch-zoom (decided by whichever happens first), double tap → fit.
 */
/** [oneFinger] — what a single finger does: "orbit" (3D), "pan", or "cursor" (2D drawings: aim, then pinch). */
internal fun Modifier.navGestures(
    engine: NavEngine,
    density: Float,
    oneFinger: String = "orbit",
    /** If set, every tap is reported with its finger count (1 = left click, 2 = right…) instead of double-tap detection. */
    onTap: ((Int) -> Unit)? = null,
    onDoubleTap: () -> Unit = {},
): Modifier = pointerInput(engine, oneFinger, onTap != null) {
    val slop = viewConfiguration.touchSlop
    var lastTapUp = 0L
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        val start = SystemClock.uptimeMillis()
        var mode = "none" // none | orbit | pan | zoom | done
        var maxPtr = 1
        var travel = 0f
        var pairIds: Pair<Long, Long>? = null
        var lastC = Offset.Zero
        var lastDist = 0f
        var panAcc = 0f
        var zoomAcc = 0f

        while (true) {
            val ev = awaitPointerEvent()
            val pressed = ev.changes.filter { it.pressed }
            if (pressed.isEmpty()) { ev.changes.forEach { it.consume() }; break }
            maxPtr = maxOf(maxPtr, pressed.size)

            if (pressed.size == 1) {
                if (mode == "pan" || mode == "zoom") { engine.end(); mode = "done" }
                if (mode == "none" || mode == "orbit") {
                    val ch = pressed[0]
                    val d = ch.position - ch.previousPosition
                    travel += d.getDistance()
                    if (mode == "none" && maxPtr == 1 && travel > slop) { mode = "orbit"; if (oneFinger != "cursor") engine.begin(oneFinger) }
                    if (mode == "orbit") {
                        if (oneFinger == "cursor") engine.pointer(d.x / density, d.y / density) else engine.drag(d.x / density, d.y / density)
                    }
                }
                pairIds = null
            } else {
                if (mode == "orbit") { engine.end(); mode = "none" }
                val a = pressed[0]; val b = pressed[1]
                val ids = a.id.value to b.id.value
                val c = (a.position + b.position) / 2f
                val dist = (a.position - b.position).getDistance()
                if (pairIds == ids && lastDist > 0f) {
                    val dc = c - lastC
                    when (mode) {
                        "none" -> {
                            panAcc += dc.getDistance()
                            zoomAcc += abs(dist - lastDist)
                            // Finger spacing always wobbles a bit: call it a pinch only when it clearly is one.
                            if (zoomAcc > slop * 2.5f && zoomAcc > panAcc * 1.5f) mode = "zoom"
                            else if (panAcc > slop) { mode = "pan"; engine.begin("pan") }
                        }
                        "zoom" -> {
                            engine.zoom(dist / lastDist)
                            panAcc += dc.getDistance()
                            zoomAcc += abs(dist - lastDist)
                            // Misread a two-finger drag as a pinch? Switch to panning on the fly.
                            if (panAcc > zoomAcc * 1.5f + slop * 2f) { engine.end(); mode = "pan"; engine.begin("pan") }
                        }
                        "pan" -> engine.drag(dc.x / density, dc.y / density)
                    }
                }
                pairIds = ids; lastC = c; lastDist = dist
            }
            ev.changes.forEach { it.consume() }
        }
        engine.end()

        val now = SystemClock.uptimeMillis()
        if (onTap != null) {
            if (mode == "none" && now - start < 300) onTap(maxPtr)
        } else if (mode == "none" && maxPtr == 1 && now - start < 300) {
            if (now - lastTapUp < 320) { onDoubleTap(); lastTapUp = 0L } else lastTapUp = now
        }
    }
}

/** While the button is held, phone rotation drives the orbit chord (gyroscope). */
@Composable
private fun TiltOrbit(enabled: Boolean, vm: AppViewModel, engine: NavEngine) {
    val context = LocalContext.current
    val eng by rememberUpdatedState(engine)
    DisposableEffect(enabled) {
        if (!enabled) return@DisposableEffect onDispose { }
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val gyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        if (gyro == null) {
            vm.message = "В этом телефоне нет гироскопа"
            return@DisposableEffect onDispose { }
        }
        eng.begin("tilt")
        var lastTs = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                if (lastTs == 0L) { lastTs = e.timestamp; return }
                val dt = (e.timestamp - lastTs) / 1_000_000_000f
                lastTs = e.timestamp
                if (dt <= 0f || dt > 0.1f) return
                val dead = 0.02f
                val gx = e.values[0].let { if (abs(it) < dead) 0f else it } // tilt forward/back
                val gy = e.values[1].let { if (abs(it) < dead) 0f else it } // tilt left/right
                val gz = e.values[2].let { if (abs(it) < dead) 0f else it } // turn like a steering wheel
                // radians → "dp of finger travel": ~1 rad ≈ 260 dp (a full flip of the phone ≈ full model turn)
                val k = 260f
                val dx = (-gy - gz) * dt * k
                val dy = (-gx) * dt * k
                if (dx != 0f || dy != 0f) eng.drag(dx, dy)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        sm.registerListener(listener, gyro, 5_000)
        onDispose {
            sm.unregisterListener(listener)
            eng.end()
        }
    }
}
