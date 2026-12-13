package ru.astra.remote.ui.screens

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.net.wifi.WifiManager
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import ru.astra.remote.AppViewModel
import ru.astra.remote.Tab
import ru.astra.remote.ui.theme.Brand

/**
 * Game controls made of ordinary keyboard and mouse input: a movement joystick on the left,
 * swipe-to-look on the right (the view follows the finger 1:1, no "stick speed").
 */
@Composable
fun GamepadScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val activity = context as? Activity
    val view = LocalView.current
    val settings = remember { context.getSharedPreferences("gamepad", Context.MODE_PRIVATE) }
    var speed by remember { mutableFloatStateOf(settings.getFloat("speed", 1.5f)) }
    /** Keys and mouse buttons ("mouse l") currently held. */
    val held = remember { mutableSetOf<String>() }

    fun set(name: String, down: Boolean) {
        if (down == (name in held)) return
        if (down) held.add(name) else held.remove(name)
        when (name) {
            "mouse l" -> if (down) vm.client.down('l') else vm.client.up('l')
            "mouse r" -> if (down) vm.client.down('r') else vm.client.up('r')
            else -> vm.client.hold(name, down)
        }
    }
    val look: (Offset) -> Unit = { vm.client.move(it.x * speed, it.y * speed) }

    fun press(name: String): (Boolean) -> Unit = { down ->
        if (down) vm.haptics.tick()
        set(name, down)
    }

    DisposableEffect(Unit) {
        // Wi-Fi power saving delays packets by up to 100+ ms; switch it off while playing.
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        @Suppress("DEPRECATION")
        val mode = if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY
        else WifiManager.WIFI_MODE_FULL_HIGH_PERF
        val lock = wifi.createWifiLock(mode, "astra:game")
        lock.acquire()
        val bars = activity?.let { WindowCompat.getInsetsController(it.window, view) }
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            held.toList().forEach { set(it, false) }
            if (lock.isHeld) lock.release()
            bars?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        // Lower layers: the two big touch areas. Buttons drawn later take their own touches.
        MoveArea(Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth(0.4f), ::set)
        Box(
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.6f)
                .drag(look, onTap = { vm.client.click('l') }),
        )

        // Top: menu keys and the hotbar.
        Row(Modifier.align(Alignment.TopCenter).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val small = Modifier.size(64.dp, 40.dp)
            PadButton("✕", small) { if (!it) vm.tab = Tab.Touchpad }
            PadButton("Esc", small, onPress = press("esc"))
            PadButton("◀", small) { if (it) vm.client.scroll(120f, 0f) }
            PadButton("▶", small) { if (it) vm.client.scroll(-120f, 0f) }
            PadButton("E", small, onPress = press("e"))
            PadButton("Q", small, onPress = press("q"))
            PadButton("×$speed", small) {
                if (it) {
                    speed = when (speed) { 1f -> 1.5f; 1.5f -> 2f; 2f -> 3f; else -> 1f }
                    settings.edit().putFloat("speed", speed).apply()
                }
            }
        }

        // Right thumb. Holding one of these and sliding also turns the view.
        Column(
            Modifier.align(Alignment.BottomEnd).padding(16.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                PadButton("ПКМ", Modifier.size(72.dp), look, press("mouse r"))
                PadButton("ЛКМ", Modifier.size(72.dp), look, press("mouse l"))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                PadButton("Shift", Modifier.size(64.dp), look, press("shift"))
                PadButton("Прыжок", Modifier.size(88.dp), look, press("space"))
            }
        }
        PadButton(
            "Бег", Modifier.align(Alignment.CenterStart).padding(start = 16.dp).size(56.dp),
            onPress = press("ctrl"),
        )
    }
}

/** Reports finger movement; a short touch that did not move is a tap. */
private fun Modifier.drag(onDrag: (Offset) -> Unit, onTap: () -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val first = awaitFirstDown()
        first.consume()
        var travelled = 0f
        var last = first.uptimeMillis
        while (true) {
            val change = awaitPointerEvent().changes.firstOrNull { it.id == first.id } ?: break
            last = change.uptimeMillis
            if (!change.pressed) break
            val delta = change.positionChange()
            travelled += delta.getDistance()
            if (delta != Offset.Zero) onDrag(delta)
            change.consume()
        }
        if (travelled < viewConfiguration.touchSlop && last - first.uptimeMillis < 200) onTap()
    }
}

/** Floating joystick: its centre is wherever the thumb lands. Holds W, A, S, D. */
@Composable
private fun MoveArea(modifier: Modifier, set: (String, Boolean) -> Unit) {
    var center by remember { mutableStateOf<Offset?>(null) }
    var knob by remember { mutableStateOf(Offset.Zero) }
    val callback by rememberUpdatedState(set)
    val radius = with(LocalDensity.current) { 56.dp.toPx() }

    fun apply(v: Offset) {
        knob = v
        callback("w", v.y < -0.35f)
        callback("s", v.y > 0.35f)
        callback("a", v.x < -0.35f)
        callback("d", v.x > 0.35f)
    }
    Box(
        modifier.pointerInput(Unit) {
            awaitEachGesture {
                val first = awaitFirstDown()
                first.consume()
                center = first.position
                try {
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == first.id } ?: break
                        if (!change.pressed) break
                        var v = (change.position - first.position) / radius
                        val length = v.getDistance()
                        if (length > 1f) v /= length
                        apply(v)
                        change.consume()
                    }
                } finally {
                    center = null
                    apply(Offset.Zero)
                }
            }
        },
    ) {
        center?.let { c ->
            Circle(c, 56, Modifier.background(Brand.Dark))
            Circle(c + knob * radius, 28, Modifier.background(Brand.Accent))
        }
    }
}

@Composable
private fun BoxScope.Circle(at: Offset, radiusDp: Int, fill: Modifier) {
    val r = with(LocalDensity.current) { radiusDp.dp.toPx() }
    Box(
        Modifier.align(Alignment.TopStart)
            .offset { IntOffset((at.x - r).toInt(), (at.y - r).toInt()) }
            .size((radiusDp * 2).dp).clip(CircleShape).then(fill),
    )
}

@Composable
private fun PadButton(
    label: String,
    modifier: Modifier,
    onDrag: ((Offset) -> Unit)? = null,
    onPress: (Boolean) -> Unit,
) {
    var down by remember { mutableStateOf(false) }
    val callback by rememberUpdatedState(onPress)
    val dragged by rememberUpdatedState(onDrag)
    Box(
        modifier.clip(CircleShape).background(if (down) Brand.Accent else Brand.Dark)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val first = awaitFirstDown()
                    first.consume()
                    down = true
                    callback(true)
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == first.id } ?: break
                            if (!change.pressed) break
                            val delta = change.positionChange()
                            if (delta != Offset.Zero) dragged?.invoke(delta)
                            change.consume()
                        }
                    } finally {
                        down = false
                        callback(false)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (down) Brand.Graphite else Brand.Bone, style = MaterialTheme.typography.labelLarge)
    }
}
