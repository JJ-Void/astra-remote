package ru.astra.remote.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import ru.astra.remote.AppViewModel
import ru.astra.remote.ui.theme.Brand

@Composable
fun GamepadScreen(vm: AppViewModel) {
    var lx by remember { mutableFloatStateOf(0f) }
    var ly by remember { mutableFloatStateOf(0f) }
    var rx by remember { mutableFloatStateOf(0f) }
    var ry by remember { mutableFloatStateOf(0f) }
    var lt by remember { mutableFloatStateOf(0f) }
    var rt by remember { mutableFloatStateOf(0f) }
    var mask by remember { mutableIntStateOf(0) }

    fun send() = vm.client.gamepad((lx * 32767).toInt(), (ly * 32767).toInt(),
        (rx * 32767).toInt(), (ry * 32767).toInt(), (lt * 255).toInt(), (rt * 255).toInt(), mask)
    fun button(bit: Int, down: Boolean) {
        mask = if (down) mask or (1 shl bit) else mask and (1 shl bit).inv()
        send()
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("ИГРОВОЙ РЕЖИМ", color = Brand.Accent, style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GameKey("LB", Modifier.weight(1f)) { button(4, it) }
            GameKey("RB", Modifier.weight(1f)) { button(5, it) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("ЛЕВЫЙ СТИК", color = Brand.Grey)
                Text("X", color = Brand.GreyDim); Slider(lx, { lx=it; send() }, valueRange=-1f..1f)
                Text("Y", color = Brand.GreyDim); Slider(ly, { ly=it; send() }, valueRange=-1f..1f)
                GameKey("L3", Modifier.fillMaxWidth()) { button(8, it) }
            }
            Column(Modifier.weight(1f)) {
                Text("ПРАВЫЙ СТИК", color = Brand.Grey)
                Text("X", color = Brand.GreyDim); Slider(rx, { rx=it; send() }, valueRange=-1f..1f)
                Text("Y", color = Brand.GreyDim); Slider(ry, { ry=it; send() }, valueRange=-1f..1f)
                GameKey("R3", Modifier.fillMaxWidth()) { button(9, it) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text("LT", color = Brand.Grey); Slider(lt, { lt=it; send() }, valueRange=0f..1f)
            }
            Column(Modifier.weight(1f)) {
                Text("RT", color = Brand.Grey); Slider(rt, { rt=it; send() }, valueRange=0f..1f)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GameKey("←", Modifier.weight(1f)) { button(12, it) }
            GameKey("↑", Modifier.weight(1f)) { button(10, it) }
            GameKey("↓", Modifier.weight(1f)) { button(11, it) }
            GameKey("→", Modifier.weight(1f)) { button(13, it) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GameKey("BACK", Modifier.weight(1f)) { button(6, it) }
            GameKey("START", Modifier.weight(1f)) { button(7, it) }
            GameKey("X", Modifier.weight(1f)) { button(2, it) }
            GameKey("Y", Modifier.weight(1f)) { button(3, it) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GameKey("A", Modifier.weight(1f)) { button(0, it) }
            GameKey("B", Modifier.weight(1f)) { button(1, it) }
        }
        Text("Кнопки пока работают как нажатие по касанию; стики и триггеры — аналоговые.",
            color = Brand.GreyDim, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun GameKey(label: String, modifier: Modifier = Modifier, onPress: (Boolean) -> Unit) {
    Box(modifier.height(48.dp).clip(RoundedCornerShape(14.dp)).background(Brand.Dark)
        .pointerInput(label) { detectTapGestures(onPress = {
            onPress(true)
            tryAwaitRelease()
            onPress(false)
        }) }, contentAlignment = Alignment.Center) {
        Text(label, color = Brand.Bone, style = MaterialTheme.typography.labelLarge)
    }
}
