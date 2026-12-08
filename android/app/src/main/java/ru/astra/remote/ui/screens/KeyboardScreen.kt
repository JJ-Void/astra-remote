package ru.astra.remote.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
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
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import ru.astra.remote.AppViewModel
import ru.astra.remote.ui.components.PadKey
import ru.astra.remote.ui.theme.Brand

private enum class Mod { Off, Once, Locked }

/** ЙЦУКЕН → physical QWERTY key, so Ctrl + «с» on a Russian phone keyboard is Ctrl+C on the PC. */
private const val RU = "йцукенгшщзхъфывапролджэячсмитьбюё"
private const val EN = "qwertyuiop[]asdfghjkl;'zxcvbnm,.`"

private fun keyName(ch: Char): String? {
    val c = ch.lowercaseChar()
    return when {
        c == ' ' -> "space"
        c in 'a'..'z' || c in '0'..'9' -> c.toString()
        RU.indexOf(c) >= 0 -> EN[RU.indexOf(c)].toString()
        c in ";=,-./`[]\\'" -> c.toString()
        else -> null
    }
}

/**
 * Typing first. The phone keyboard opens by itself; right above it sits one row with the keys a phone
 * keyboard lacks, in typing order. Everything rarer lives in the "⋯" tray, rows ordered so that the most
 * frequent one is closest to the thumb.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KeyboardScreen(vm: AppViewModel) {
    var text by remember { mutableStateOf("") }
    var more by rememberSaveable { mutableStateOf(false) }
    val mods = remember { mutableStateMapOf<String, Mod>() }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val imeVisible = WindowInsets.isImeVisible

    LaunchedEffect(Unit) {
        delay(250)
        runCatching { focus.requestFocus(); keyboard?.show() }
    }

    val modOrder = listOf("ctrl", "alt", "shift", "win")
    fun activeMods() = modOrder.filter { (mods[it] ?: Mod.Off) != Mod.Off }
    fun consumeMods() { modOrder.forEach { if (mods[it] == Mod.Once) mods[it] = Mod.Off } }
    fun press(key: String) {
        vm.client.key((activeMods() + key).joinToString("+"))
        vm.haptics.click()
        consumeMods()
    }
    fun cycle(m: String) {
        mods[m] = when (mods[m] ?: Mod.Off) { Mod.Off -> Mod.Once; Mod.Once -> Mod.Locked; Mod.Locked -> Mod.Off }
        vm.haptics.tick()
    }
    fun combo(c: String) { vm.client.key(c); vm.haptics.click() }
    fun openKeyboard() { runCatching { focus.requestFocus(); keyboard?.show() } }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        // ── 1. The text: what you type goes to the PC letter by letter ──
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brand.Dark)
                .clickable { openKeyboard() }
                .padding(start = 18.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Keyboard, null, tint = Brand.Accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f).padding(vertical = 18.dp)) {
                if (text.isEmpty()) Text(
                    if (activeMods().isNotEmpty()) "Нажмите букву — уйдёт как сочетание" else "Печатайте — текст сразу на ПК",
                    color = Brand.GreyDim, style = MaterialTheme.typography.bodyLarge,
                )
                BasicTextField(
                    value = text,
                    onValueChange = { new ->
                        val old = text
                        var common = 0
                        val n = minOf(old.length, new.length)
                        while (common < n && old[common] == new[common]) common++
                        val inserted = new.substring(common)
                        val removed = old.length - common
                        // Modifier held + one typed character → a shortcut (Ctrl+C, Ctrl+S…), not text.
                        val shortcut = if (activeMods().isNotEmpty() && removed == 0 && inserted.length == 1) keyName(inserted[0]) else null
                        if (shortcut != null) {
                            press(shortcut)
                        } else {
                            repeat(removed) { vm.client.key("backspace") }
                            if (inserted.isNotEmpty()) {
                                inserted.split('\n').forEachIndexed { i, part ->
                                    if (i > 0) vm.client.key("enter")
                                    vm.client.text(part)
                                }
                                vm.haptics.tick()
                            }
                            text = new
                        }
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = Brand.Bone),
                    cursorBrush = SolidColor(Brand.Accent),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Send,
                    ),
                    keyboardActions = KeyboardActions(onSend = { press("enter"); text = "" }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
            if (text.isNotEmpty()) {
                PadKey(icon = Icons.Rounded.Close, height = 40.dp, radius = 12.dp, color = Brand.Surface,
                    modifier = Modifier.width(40.dp), onClick = { text = "" })
            }
        }

        // Free space; when the phone keyboard is hidden, show how to bring it back.
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (!imeVisible) {
                Column(
                    Modifier.clip(RoundedCornerShape(18.dp)).clickable { openKeyboard() }.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Rounded.Keyboard, null, tint = Brand.Line, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(8.dp))
                    Text("Нажмите, чтобы открыть клавиатуру", style = MaterialTheme.typography.bodySmall,
                        color = Brand.GreyDim, textAlign = TextAlign.Center)
                }
            }
        }

        // ── 3. Tray with rarer keys. Top = rarest, bottom (next to the thumb) = most used ──
        AnimatedVisibility(more, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..12).forEach { i ->
                        PadKey(Modifier.width(52.dp), label = "F$i", height = 42.dp, radius = 12.dp, onClick = { press("f$i") })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Key("Home") { press("home") }
                    Key("End") { press("end") }
                    Key("PgUp") { press("pageup") }
                    Key("PgDn") { press("pagedown") }
                    Key("Del") { press("delete") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ModKey("Alt", mods["alt"] ?: Mod.Off) { cycle("alt") }
                    ModKey("Shift", mods["shift"] ?: Mod.Off) { cycle("shift") }
                    ModKey("Win", mods["win"] ?: Mod.Off) { cycle("win") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Key(icon = Icons.AutoMirrored.Rounded.Undo) { combo("ctrl+z") }
                    Key(icon = Icons.Rounded.ContentCut) { combo("ctrl+x") }
                    Key(icon = Icons.Rounded.ContentCopy) { combo("ctrl+c") }
                    Key(icon = Icons.Rounded.ContentPaste) { combo("ctrl+v") }
                    Key(icon = Icons.Rounded.SelectAll) { combo("ctrl+a") }
                }
            }
        }

        // ── 2. Accessory bar: right on top of the phone keyboard, in typing order ──
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Brand.Dark).padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Key("Esc", bar = true) { press("esc") }
            Key(icon = Icons.AutoMirrored.Rounded.KeyboardTab, bar = true) { press("tab") }
            ModKey("Ctrl", mods["ctrl"] ?: Mod.Off, bar = true) { cycle("ctrl") }
            Key(icon = Icons.Rounded.KeyboardArrowLeft, bar = true) { press("left") }
            Key(icon = Icons.Rounded.KeyboardArrowUp, bar = true) { press("up") }
            Key(icon = Icons.Rounded.KeyboardArrowDown, bar = true) { press("down") }
            Key(icon = Icons.Rounded.KeyboardArrowRight, bar = true) { press("right") }
            PadKey(Modifier.weight(1f), icon = Icons.Rounded.MoreHoriz, active = more, height = 44.dp, radius = 12.dp,
                color = Brand.Surface, onClick = { more = !more; vm.haptics.tick() })
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun RowScope.Key(
    label: String? = null,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    bar: Boolean = false,
    onClick: () -> Unit,
) {
    PadKey(Modifier.weight(1f), icon = icon, label = label, height = if (bar) 44.dp else 42.dp, radius = 12.dp,
        color = if (bar) Brand.Surface else Brand.Dark, onClick = onClick)
}

/** Sticky modifier: tap = next key only, tap again = locked (●), third tap = off. */
@Composable
private fun RowScope.ModKey(label: String, state: Mod, bar: Boolean = false, onClick: () -> Unit) {
    PadKey(
        Modifier.weight(if (bar) 1.25f else 1f),
        label = if (state == Mod.Locked) "$label●" else label,
        active = state != Mod.Off,
        height = if (bar) 44.dp else 42.dp, radius = 12.dp,
        color = if (bar) Brand.Surface else Brand.Dark,
        onClick = onClick,
    )
}
