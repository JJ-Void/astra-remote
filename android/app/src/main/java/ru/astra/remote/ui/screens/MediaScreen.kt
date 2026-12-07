package ru.astra.remote.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.astra.remote.AppViewModel
import ru.astra.remote.ui.components.BrandCard
import ru.astra.remote.ui.components.BrandSlider
import ru.astra.remote.ui.components.Label
import ru.astra.remote.ui.components.PadKey
import ru.astra.remote.ui.theme.Brand

@Composable
fun MediaScreen(vm: AppViewModel) {
    val volume by vm.client.volume.collectAsState()
    var dragging by remember { mutableStateOf(false) }
    var local by remember { mutableFloatStateOf(50f) }
    var lastSent by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.client.volume("get") }
    LaunchedEffect(volume, dragging) {
        val v = volume
        if (!dragging && v != null && v.level >= 0) local = v.level.toFloat()
    }

    val known = (volume?.level ?: -1) >= 0
    val muted = volume?.muted == true

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        BrandCard(color = Brand.Accent, radius = 28.dp, padding = androidx.compose.foundation.layout.PaddingValues(22.dp)) {
            Label("Громкость ПК", color = Brand.AccentInk)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    if (known) local.toInt().toString() else "—",
                    style = MaterialTheme.typography.displayLarge, color = Brand.Graphite,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (muted) "без звука" else if (known) "%" else "",
                    style = MaterialTheme.typography.titleLarge, color = Brand.AccentInk,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
            }
            Spacer(Modifier.height(4.dp))
            BrandSlider(
                value = local, range = 0f..100f, onAccent = true,
                onChange = {
                    dragging = true
                    local = it
                    val now = System.currentTimeMillis()
                    if (now - lastSent > 60) { vm.client.volume("set ${it.toInt()}"); lastSent = now }
                },
                onFinished = {
                    dragging = false
                    vm.client.volume("set ${local.toInt()}")
                    vm.haptics.tick()
                },
            )
            if (!known) Text(
                "Точный уровень недоступен — работают кнопки ниже",
                style = MaterialTheme.typography.bodySmall, color = Brand.AccentInk,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PadKey(Modifier.weight(1f), icon = Icons.AutoMirrored.Rounded.VolumeDown, height = 64.dp,
                onClick = { vm.client.volume("down"); vm.haptics.tick() })
            PadKey(Modifier.weight(1f), icon = Icons.AutoMirrored.Rounded.VolumeOff, active = muted, height = 64.dp,
                onClick = { vm.client.volume("mute"); vm.haptics.click() })
            PadKey(Modifier.weight(1f), icon = Icons.AutoMirrored.Rounded.VolumeUp, height = 64.dp,
                onClick = { vm.client.volume("up"); vm.haptics.tick() })
        }
        if (vm.prefs.volumeKeys) {
            Text(
                "Кнопки громкости телефона тоже управляют звуком ПК",
                style = MaterialTheme.typography.bodySmall, color = Brand.Grey, modifier = Modifier.padding(top = 8.dp, start = 4.dp),
            )
        }

        Spacer(Modifier.height(18.dp))
        Label("Воспроизведение", modifier = Modifier.padding(start = 4.dp, bottom = 10.dp))
        BrandCard(radius = 28.dp) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PadKey(Modifier.weight(1f), icon = Icons.Rounded.SkipPrevious, height = 64.dp,
                    onClick = { vm.client.media("prev"); vm.haptics.click() })
                PadKey(Modifier.weight(1.4f), icon = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    accent = true, height = 80.dp, radius = 26.dp,
                    onClick = { vm.client.media("play"); playing = !playing; vm.haptics.click() })
                PadKey(Modifier.weight(1f), icon = Icons.Rounded.SkipNext, height = 64.dp,
                    onClick = { vm.client.media("next"); vm.haptics.click() })
            }
            Spacer(Modifier.height(12.dp))
            PadKey(Modifier.fillMaxWidth(), icon = Icons.Rounded.Stop, label = "Стоп", height = 48.dp,
                onClick = { vm.client.media("stop"); playing = false; vm.haptics.click() })
        }
        Spacer(Modifier.height(24.dp))
    }
}
