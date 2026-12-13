package ru.astra.remote.ui.screens

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import ru.astra.remote.AppViewModel
import ru.astra.remote.Tab
import ru.astra.remote.net.RemoteClient
import ru.astra.remote.ui.theme.Brand

/** Current controller state. Every change is sent; held input is also resent (UDP may drop). */
private class Pad(private val client: RemoteClient) {
    var lx = 0
    var ly = 0
    var rx = 0
    var ry = 0
    var lt = 0
    var rt = 0
    var keys = true // keyboard and mouse instead of an Xbox controller
    private var buttons = 0
    private var repeats = 0

    fun button(bit: Int, down: Boolean) {
        buttons = if (down) buttons or (1 shl bit) else buttons and (1 shl bit).inv()
        changed()
    }

    fun changed() {
        repeats = 5 // keep resending for a moment after a release
        send()
    }

    fun heartbeat() {
        val held = buttons != 0 || lx != 0 || ly != 0 || rx != 0 || ry != 0 || lt != 0 || rt != 0
        if (held) send() else if (repeats > 0) { repeats--; send() }
    }

    fun release() {
        lx = 0; ly = 0; rx = 0; ry = 0; lt = 0; rt = 0; buttons = 0
        send()
    }

    private fun send() = client.gamepad(lx, ly, rx, ry, lt, rt, buttons, keys)
}

@Composable
fun GamepadScreen(vm: AppViewModel) {
    val pad = remember { Pad(vm.client) }
    val missing by vm.client.padMissing.collectAsState()
    val activity = LocalContext.current as? Activity
    val view = LocalView.current
    val context = LocalContext.current
    val settings = remember { context.getSharedPreferences("gamepad", Context.MODE_PRIVATE) }
    var keys by remember { mutableStateOf(settings.getBoolean("keys", true)) }
    pad.keys = keys

    DisposableEffect(Unit) {
        val bars = activity?.let { WindowCompat.getInsetsController(it.window, view) }
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            pad.release()
            bars?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    LaunchedEffect(pad) {
        while (true) {
            delay(80)
            pad.heartbeat()
        }
    }

    fun press(bit: Int): (Boolean) -> Unit = { down ->
        if (down) vm.haptics.tick()
        pad.button(bit, down)
    }

    Row(
        Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // Left hand
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PadButton("LT", Modifier.size(84.dp, 48.dp)) { down -> pad.lt = if (down) 255 else 0; pad.changed() }
                PadButton("LB", Modifier.size(84.dp, 48.dp), press(4))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stick { x, y -> pad.lx = x; pad.ly = y; pad.changed() }
                Cross("▲" to 10, "◀" to 12, "▶" to 13, "▼" to 11, ::press)
            }
            PadButton("L3", Modifier.size(64.dp, 40.dp), press(8))
        }
        // Middle
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "ВЫЙТИ", color = Brand.Grey, style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.clickable { vm.tab = Tab.Touchpad }.padding(12.dp),
            )
            Text(
                if (keys) "МЫШЬ + КЛАВИШИ ⇄" else "XBOX ⇄",
                color = Brand.Accent, style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.clickable {
                    pad.release()
                    keys = !keys
                    settings.edit().putBoolean("keys", keys).apply()
                }.padding(8.dp),
            )
            PadButton("BACK", Modifier.size(72.dp, 40.dp), press(6))
            PadButton("START", Modifier.size(72.dp, 40.dp), press(7))
            if (missing && !keys) {
                Text(
                    "На ПК нет драйвера\nViGEmBus", color = Brand.Red,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        // Right hand
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PadButton("RB", Modifier.size(84.dp, 48.dp), press(5))
                PadButton("RT", Modifier.size(84.dp, 48.dp)) { down -> pad.rt = if (down) 255 else 0; pad.changed() }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Cross("Y" to 3, "X" to 2, "B" to 1, "A" to 0, ::press)
                Stick { x, y -> pad.rx = x; pad.ry = y; pad.changed() }
            }
            PadButton("R3", Modifier.size(64.dp, 40.dp), press(9))
        }
    }
}

/** Four buttons in a diamond: top, left, right, bottom. */
@Composable
private fun Cross(
    top: Pair<String, Int>, left: Pair<String, Int>, right: Pair<String, Int>, bottom: Pair<String, Int>,
    press: (Int) -> (Boolean) -> Unit,
) {
    val cell = Modifier.size(44.dp)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        PadButton(top.first, cell, press(top.second))
        Row {
            PadButton(left.first, cell, press(left.second))
            Spacer(Modifier.width(44.dp).height(44.dp))
            PadButton(right.first, cell, press(right.second))
        }
        PadButton(bottom.first, cell, press(bottom.second))
    }
}

@Composable
private fun PadButton(label: String, modifier: Modifier, onPress: (Boolean) -> Unit) {
    var down by remember { mutableStateOf(false) }
    val callback by rememberUpdatedState(onPress)
    Box(
        modifier.clip(CircleShape).background(if (down) Brand.Accent else Brand.Dark)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    down = true
                    callback(true)
                    try {
                        do {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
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

/** Analog stick: reports -32767..32767, up is positive; springs back on release. */
@Composable
private fun Stick(onMove: (Int, Int) -> Unit) {
    var knob by remember { mutableStateOf(Offset.Zero) }
    val callback by rememberUpdatedState(onMove)
    Box(
        Modifier.size(130.dp).clip(CircleShape).background(Brand.Dark)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val first = awaitFirstDown()
                    val radius = size.width / 2f
                    fun moveTo(position: Offset) {
                        var v = (position - Offset(radius, radius)) / radius
                        val length = v.getDistance()
                        if (length > 1f) v /= length
                        knob = v
                        callback((v.x * 32767).toInt(), (-v.y * 32767).toInt())
                    }
                    try {
                        moveTo(first.position)
                        first.consume()
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == first.id } ?: break
                            if (!change.pressed) break
                            moveTo(change.position)
                            change.consume()
                        }
                    } finally {
                        knob = Offset.Zero
                        callback(0, 0)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.graphicsLayer {
                translationX = knob.x * 40.dp.toPx()
                translationY = knob.y * 40.dp.toPx()
            }.size(56.dp).clip(CircleShape).background(Brand.Accent),
        )
    }
}
