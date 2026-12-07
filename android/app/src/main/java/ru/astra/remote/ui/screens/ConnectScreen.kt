package ru.astra.remote.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ru.astra.remote.AppViewModel
import ru.astra.remote.data.SavedPc
import ru.astra.remote.ui.components.BrandCard
import ru.astra.remote.ui.components.Eyebrow
import ru.astra.remote.ui.components.Label
import ru.astra.remote.ui.components.PadKey
import ru.astra.remote.ui.components.SectionTitle
import ru.astra.remote.ui.theme.Brand

@Composable
fun ConnectScreen(vm: AppViewModel) {
    var manual by rememberSaveable { mutableStateOf("") }
    val last = vm.prefs.lastPc

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Eyebrow("01", "Подключение", Modifier.weight(1f))
            IconButton(onClick = { vm.showSettings = true }) {
                Icon(Icons.Rounded.Settings, contentDescription = "Настройки", tint = Brand.Grey)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Astra Remote", style = MaterialTheme.typography.headlineLarge, color = Brand.Bone)
        Spacer(Modifier.height(20.dp))

        // Hero card
        BrandCard(color = Brand.Accent, radius = 28.dp, padding = PaddingValues(22.dp)) {
            Label("Пульт для компьютера", color = Brand.AccentInk)
            Spacer(Modifier.height(6.dp))
            Text("Тачпад, аэромышь,\nзвук и клавиатура", style = MaterialTheme.typography.headlineSmall, color = Brand.Graphite)
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (vm.scanning || vm.connectingTo != null) {
                    CircularProgressIndicator(Modifier.size(16.dp), color = Brand.Graphite, strokeWidth = 2.dp)
                } else {
                    PulseDot()
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    when {
                        vm.connectingTo != null -> "Подключаемся к ${vm.connectingTo?.name}…"
                        vm.scanning -> "Ищем компьютеры в сети…"
                        vm.found.isEmpty() -> "Компьютеры не найдены"
                        else -> "Найдено: ${vm.found.size}"
                    },
                    style = MaterialTheme.typography.labelLarge, color = Brand.Graphite,
                )
            }
        }

        Spacer(Modifier.height(24.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("Компьютеры рядом", Modifier.weight(1f))
            IconButton(onClick = { vm.scan(); vm.haptics.tick() }, enabled = !vm.scanning) {
                Icon(Icons.Rounded.Refresh, "Обновить", tint = if (vm.scanning) Brand.GreyDim else Brand.Accent)
            }
        }

        val list = buildList {
            vm.found.forEach { add(SavedPc(it.host, it.port, it.name)) }
            if (last != null && none { it.host == last.host }) add(last)
        }
        if (list.isEmpty() && !vm.scanning) {
            BrandCard {
                Text("Запустите Astra Remote на ПК", style = MaterialTheme.typography.titleMedium, color = Brand.Bone)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Телефон и компьютер должны быть в одной Wi‑Fi сети. При первом запуске Windows спросит " +
                        "доступ к сети — разрешите его. Если компьютер не находится, введите его IP ниже.",
                    style = MaterialTheme.typography.bodyMedium, color = Brand.Grey,
                )
            }
        }
        list.forEach { pc ->
            val online = vm.found.any { it.host == pc.host }
            val paired = vm.prefs.token(pc.host) != null
            BrandCard(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                padding = PaddingValues(16.dp),
                onClick = { vm.connect(pc); vm.haptics.click() },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                            .background(if (online) Brand.AccentDeep.copy(alpha = 0.6f) else Brand.Surface),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Computer, null, tint = if (online) Brand.AccentLight else Brand.Grey)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(pc.name, style = MaterialTheme.typography.titleMedium, color = Brand.Bone, maxLines = 1)
                        Text(
                            buildString {
                                append(pc.host)
                                append(if (online) " · в сети" else " · не найден")
                                if (paired) append(" · привязан")
                            },
                            style = MaterialTheme.typography.bodySmall, color = Brand.Grey,
                        )
                    }
                    if (vm.connectingTo?.host == pc.host) {
                        CircularProgressIndicator(Modifier.size(22.dp), color = Brand.Accent, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Brand.Grey)
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        SectionTitle("Подключить по адресу")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(18.dp)).background(Brand.Dark).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Wifi, null, tint = Brand.Grey, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (manual.isEmpty()) Text("192.168.1.10", color = Brand.GreyDim, style = MaterialTheme.typography.bodyLarge)
                    BasicTextField(
                        value = manual, onValueChange = { manual = it.trim() }, singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = Brand.Bone),
                        cursorBrush = SolidColor(Brand.Accent),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { vm.connectManual(manual) }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            PadKey(icon = Icons.AutoMirrored.Rounded.ArrowForward, accent = true, modifier = Modifier.width(56.dp),
                onClick = { vm.connectManual(manual); vm.haptics.click() })
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun PulseDot() {
    val t = rememberInfiniteTransition(label = "pulse")
    val a by t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a")
    Box(Modifier.size(10.dp).alpha(a).clip(CircleShape).background(Brand.Graphite))
}

@Composable
fun PinDialog(vm: AppViewModel) {
    val req = vm.pinRequest ?: return
    var pin by remember(req) { mutableStateOf("") }
    androidx.compose.ui.window.Dialog(onDismissRequest = { vm.dismissPin() }) {
        Column(
            Modifier.clip(RoundedCornerShape(28.dp)).background(Brand.Dark).padding(24.dp),
        ) {
            Eyebrow("PIN", req.pc.name)
            Spacer(Modifier.height(10.dp))
            Text("Введите PIN с экрана ПК", style = MaterialTheme.typography.headlineSmall, color = Brand.Bone)
            Spacer(Modifier.height(6.dp))
            Text(
                req.error ?: "Он показан в окне Astra Remote на компьютере. Нужно только один раз.",
                style = MaterialTheme.typography.bodyMedium, color = if (req.error != null) Brand.Red else Brand.Grey,
            )
            Spacer(Modifier.height(20.dp))
            // 4 boxes
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                (0 until 4).forEach { i ->
                    val ch = pin.getOrNull(i)?.toString() ?: ""
                    val focused = i == pin.length
                    Box(
                        Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(16.dp))
                            .background(if (ch.isNotEmpty()) Brand.Accent else Brand.Surface),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(ch, style = MaterialTheme.typography.headlineMedium,
                            color = if (ch.isNotEmpty()) Brand.Graphite else Brand.Grey)
                        if (focused) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)
                            .size(width = 18.dp, height = 2.dp).background(Brand.Accent))
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            // Numeric keypad
            val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "⌫", "0", "OK")
            keys.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                    row.forEach { k ->
                        PadKey(
                            Modifier.weight(1f), label = k, height = 52.dp,
                            accent = k == "OK" && pin.length == 4,
                            onClick = {
                                vm.haptics.tick()
                                when (k) {
                                    "⌫" -> pin = pin.dropLast(1)
                                    "OK" -> if (pin.length == 4) vm.submitPin(pin)
                                    else -> if (pin.length < 4) {
                                        pin += k
                                        if (pin.length == 4) vm.submitPin(pin)
                                    }
                                }
                            },
                        )
                    }
                }
            }
            if (vm.connectingTo != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    CircularProgressIndicator(Modifier.size(20.dp), color = Brand.Accent, strokeWidth = 2.dp)
                }
            }
        }
    }
}
