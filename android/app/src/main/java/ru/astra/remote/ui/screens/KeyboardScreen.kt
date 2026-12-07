package ru.astra.remote.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ru.astra.remote.AppViewModel
import ru.astra.remote.ui.components.Label
import ru.astra.remote.ui.components.PadKey
import ru.astra.remote.ui.theme.Brand

private val KEY_H: Dp = 52.dp
private val GAP: Dp = 8.dp

/**
 * Layout mirrors a physical keyboard so things are where the hand expects them:
 *   text field + edit toolbar → main keys (Esc/Tab…⌫, modifiers + space + enter at the bottom)
 *   → navigation cluster (inverted-T arrows) → function row.
 */
@Composable
fun KeyboardScreen(vm: AppViewModel) {
    var text by remember { mutableStateOf("") }
    var mods by remember { mutableStateOf(setOf<String>()) }
    val order = listOf("ctrl", "win", "alt", "shift")

    fun press(key: String) {
        vm.client.key((order.filter { it in mods } + key).joinToString("+"))
        vm.haptics.click()
        if (mods.isNotEmpty()) mods = emptySet()
    }
    fun combo(c: String) { vm.client.key(c); vm.haptics.click() }
    fun toggle(m: String) { mods = if (m in mods) mods - m else mods + m; vm.haptics.tick() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        // ── Text field with its edit toolbar attached (one unit: "what I type") ──
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brand.Dark)) {
            Row(Modifier.padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Keyboard, null, tint = Brand.Accent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Box(Modifier.weight(1f).padding(vertical = 18.dp)) {
                    if (text.isEmpty()) Text("Нажмите и печатайте — текст сразу на ПК",
                        color = Brand.GreyDim, style = MaterialTheme.typography.bodyLarge)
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
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (text.isNotEmpty()) {
                    PadKey(icon = Icons.Rounded.Close, height = 40.dp, radius = 12.dp, color = Brand.Surface, modifier = Modifier.width(40.dp),
                        onClick = { text = "" })
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ToolKey(Icons.AutoMirrored.Rounded.Undo) { combo("ctrl+z") }
                ToolKey(Icons.Rounded.ContentCut) { combo("ctrl+x") }
                ToolKey(Icons.Rounded.ContentCopy) { combo("ctrl+c") }
                ToolKey(Icons.Rounded.ContentPaste) { combo("ctrl+v") }
                ToolKey(Icons.Rounded.SelectAll) { combo("ctrl+a") }
            }
        }

        // ── Main keys ──
        Group("Клавиши", if (mods.isNotEmpty()) "${mods.joinToString(" + ") { it.replaceFirstChar(Char::uppercase) }} + …" else null)
        Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
            K("Esc") { press("esc") }
            K(icon = Icons.AutoMirrored.Rounded.KeyboardTab) { press("tab") }
            K("Del") { press("delete") }
            K(icon = Icons.AutoMirrored.Rounded.Backspace, weight = 1.5f) { press("backspace") }
        }
        Spacer(Modifier.height(GAP))
        Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
            K("Ctrl", active = "ctrl" in mods) { toggle("ctrl") }
            K("Win", active = "win" in mods) { toggle("win") }
            K("Alt", active = "alt" in mods) { toggle("alt") }
            K("Shift", active = "shift" in mods, weight = 1.5f) { toggle("shift") }
        }
        Spacer(Modifier.height(GAP))
        Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
            K("Пробел", weight = 3f) { press("space") }
            K(icon = Icons.AutoMirrored.Rounded.KeyboardReturn, accent = true, weight = 1.5f) { press("enter") }
        }

        // ── Navigation cluster (as on a full-size keyboard) ──
        Group("Навигация")
        Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
            K("Home") { press("home") }
            Spacer(Modifier.weight(1f))
            K(icon = Icons.Rounded.KeyboardArrowUp) { press("up") }
            Spacer(Modifier.weight(1f))
            K("PgUp") { press("pageup") }
        }
        Spacer(Modifier.height(GAP))
        Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
            K("End") { press("end") }
            K(icon = Icons.Rounded.KeyboardArrowLeft) { press("left") }
            K(icon = Icons.Rounded.KeyboardArrowDown) { press("down") }
            K(icon = Icons.Rounded.KeyboardArrowRight) { press("right") }
            K("PgDn") { press("pagedown") }
        }

        // ── Function row ──
        Group("F1 – F12")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(GAP)) {
            (1..12).forEach { i -> PadKey(Modifier.width(60.dp), label = "F$i", height = 48.dp, onClick = { press("f$i") }) }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Group(title: String, hint: String? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Label(title, modifier = Modifier.weight(1f))
        if (hint != null) Label(hint, color = Brand.AccentLight)
    }
}

@Composable
private fun RowScope.K(
    label: String? = null,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    weight: Float = 1f,
    accent: Boolean = false,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    PadKey(Modifier.weight(weight), icon = icon, label = label, accent = accent, active = active, height = KEY_H, onClick = onClick)
}

@Composable
private fun RowScope.ToolKey(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    PadKey(Modifier.weight(1f), icon = icon, height = 44.dp, radius = 14.dp, color = Brand.Surface, onClick = onClick)
}
