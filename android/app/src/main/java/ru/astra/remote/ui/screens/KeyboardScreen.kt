package ru.astra.remote.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.KeyboardTab
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import ru.astra.remote.AppViewModel
import ru.astra.remote.ui.components.PadKey
import ru.astra.remote.ui.components.SectionTitle
import ru.astra.remote.ui.theme.Brand

@Composable
fun KeyboardScreen(vm: AppViewModel) {
    var text by remember { mutableStateOf("") }
    val mods = remember { mutableStateOf(setOf<String>()) }
    val focus = remember { FocusRequester() }

    fun press(key: String) {
        val combo = (mods.value.toList().sortedBy { listOf("ctrl", "alt", "shift", "win").indexOf(it) } + key).joinToString("+")
        vm.client.key(combo)
        vm.haptics.click()
        if (mods.value.isNotEmpty()) mods.value = emptySet()
    }

    fun combo(c: String) { vm.client.key(c); vm.haptics.click() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
    ) {
        // Live typing field: every change is mirrored to the PC (append / backspace).
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brand.Dark).padding(start = 18.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Keyboard, null, tint = Brand.Accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f).padding(vertical = 18.dp)) {
                if (text.isEmpty()) Text("Печатайте — текст сразу на ПК", color = Brand.GreyDim, style = MaterialTheme.typography.bodyLarge)
                BasicTextField(
                    value = text,
                    onValueChange = { new ->
                        val old = text
                        var common = 0
                        val n = minOf(old.length, new.length)
                        while (common < n && old[common] == new[common]) common++
                        repeat(old.length - common) { vm.client.key("backspace") }
                        val inserted = new.substring(common)
                        if (inserted.isNotEmpty()) {
                            inserted.split('\n').forEachIndexed { i, part ->
                                if (i > 0) vm.client.key("enter")
                                vm.client.text(part)
                            }
                            vm.haptics.tick()
                        }
                        text = new
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = Brand.Bone),
                    cursorBrush = SolidColor(Brand.Accent),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Send,
                    ),
                    keyboardActions = KeyboardActions(onSend = { vm.client.key("enter"); vm.haptics.click(); text = "" }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
            PadKey(icon = Icons.Rounded.Close, height = 44.dp, radius = 14.dp, modifier = Modifier.width(44.dp),
                onClick = { text = "" })
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PadKey(Modifier.weight(1f), icon = Icons.Rounded.Keyboard, label = "Клавиатура", height = 48.dp,
                onClick = { runCatching { focus.requestFocus() } })
            PadKey(Modifier.weight(1f), icon = Icons.AutoMirrored.Rounded.Backspace, height = 48.dp,
                onClick = { combo("backspace") })
            PadKey(Modifier.weight(1f), icon = Icons.AutoMirrored.Rounded.KeyboardReturn, accent = true, height = 48.dp,
                onClick = { combo("enter") })
        }

        Spacer(Modifier.height(20.dp))
        SectionTitle("Модификаторы")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("ctrl" to "Ctrl", "alt" to "Alt", "shift" to "Shift", "win" to "Win").forEach { (k, l) ->
                PadKey(Modifier.weight(1f), label = l, active = k in mods.value, height = 48.dp, onClick = {
                    mods.value = if (k in mods.value) mods.value - k else mods.value + k
                    vm.haptics.tick()
                })
            }
        }
        if (mods.value.isNotEmpty()) {
            Text("Нажмите клавишу ниже — модификатор применится к ней",
                style = MaterialTheme.typography.bodySmall, color = Brand.Grey, modifier = Modifier.padding(top = 6.dp))
        }

        Spacer(Modifier.height(20.dp))
        SectionTitle("Клавиши")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PadKey(Modifier.weight(1f), label = "Esc", height = 52.dp, onClick = { press("esc") })
            PadKey(Modifier.weight(1f), icon = Icons.AutoMirrored.Rounded.KeyboardTab, height = 52.dp, onClick = { press("tab") })
            PadKey(Modifier.weight(1f), label = "Del", height = 52.dp, onClick = { press("delete") })
            PadKey(Modifier.weight(1f), label = "Space", height = 52.dp, onClick = { press("space") })
        }
        Spacer(Modifier.height(8.dp))
        // Arrow cluster + navigation keys
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PadKey(Modifier.weight(1f), label = "Home", height = 52.dp, onClick = { press("home") })
                    PadKey(Modifier.weight(1f), label = "PgUp", height = 52.dp, onClick = { press("pageup") })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PadKey(Modifier.weight(1f), label = "End", height = 52.dp, onClick = { press("end") })
                    PadKey(Modifier.weight(1f), label = "PgDn", height = 52.dp, onClick = { press("pagedown") })
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Spacer(Modifier.weight(1f))
                    PadKey(Modifier.weight(1f), icon = Icons.Rounded.KeyboardArrowUp, height = 52.dp, onClick = { press("up") })
                    Spacer(Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PadKey(Modifier.weight(1f), icon = Icons.Rounded.KeyboardArrowLeft, height = 52.dp, onClick = { press("left") })
                    PadKey(Modifier.weight(1f), icon = Icons.Rounded.KeyboardArrowDown, height = 52.dp, onClick = { press("down") })
                    PadKey(Modifier.weight(1f), icon = Icons.Rounded.KeyboardArrowRight, height = 52.dp, onClick = { press("right") })
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        SectionTitle("Сочетания")
        val shortcuts = listOf(
            Triple(Icons.Rounded.ContentCopy, "Копировать", "ctrl+c"),
            Triple(Icons.Rounded.ContentPaste, "Вставить", "ctrl+v"),
            Triple(Icons.Rounded.ContentCut, "Вырезать", "ctrl+x"),
            Triple(Icons.AutoMirrored.Rounded.Undo, "Отменить", "ctrl+z"),
            Triple(Icons.Rounded.SelectAll, "Выделить всё", "ctrl+a"),
            Triple(Icons.Rounded.Save, "Сохранить", "ctrl+s"),
        )
        shortcuts.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                row.forEach { (icon, label, keys) ->
                    PadKey(Modifier.weight(1f), icon = icon, label = label, height = 52.dp, onClick = { combo(keys) })
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PadKey(Modifier.weight(1f), label = "Alt + Tab", height = 52.dp, onClick = { combo("alt+tab") })
            PadKey(Modifier.weight(1f), label = "Alt + F4", height = 52.dp, onClick = { combo("alt+f4") })
        }

        Spacer(Modifier.height(20.dp))
        SectionTitle("F-клавиши")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (1..12).forEach { i ->
                PadKey(Modifier.width(60.dp), label = "F$i", height = 48.dp, onClick = { press("f$i") })
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
