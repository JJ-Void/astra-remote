package ru.astra.remote.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowRightAlt
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.Looks
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.RoundedCorner
import androidx.compose.material.icons.rounded.SquareFoot
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Texture
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.astra.remote.AppViewModel
import ru.astra.remote.data.Chord
import ru.astra.remote.data.NavProfile
import ru.astra.remote.ui.components.Label
import ru.astra.remote.ui.components.PadKey
import ru.astra.remote.ui.components.Segmented
import ru.astra.remote.ui.theme.Brand

private data class Cmd(val icon: ImageVector, val label: String, val command: String)

// Global (underscore) command names work in any language version of AutoCAD.
private val DRAW = listOf(
    Cmd(Icons.Rounded.HorizontalRule, "Отрезок", "_LINE"),
    Cmd(Icons.Rounded.Timeline, "Полилиния", "_PLINE"),
    Cmd(Icons.Rounded.CropSquare, "Прямоуг.", "_RECTANG"),
    Cmd(Icons.Rounded.RadioButtonUnchecked, "Круг", "_CIRCLE"),
    Cmd(Icons.Rounded.Looks, "Дуга", "_ARC"),
    Cmd(Icons.Rounded.Texture, "Штриховка", "_HATCH"),
)
private val MODIFY = listOf(
    Cmd(Icons.Rounded.OpenWith, "Перенести", "_MOVE"),
    Cmd(Icons.Rounded.ContentCopy, "Копировать", "_COPY"),
    Cmd(Icons.Rounded.RotateRight, "Повернуть", "_ROTATE"),
    Cmd(Icons.Rounded.Flip, "Зеркало", "_MIRROR"),
    Cmd(Icons.Rounded.FilterNone, "Подобие", "_OFFSET"),
    Cmd(Icons.Rounded.ContentCut, "Обрезать", "_TRIM"),
    Cmd(Icons.AutoMirrored.Rounded.ArrowRightAlt, "Удлинить", "_EXTEND"),
    Cmd(Icons.Rounded.RoundedCorner, "Сопряжение", "_FILLET"),
    Cmd(Icons.Rounded.AspectRatio, "Масштаб", "_SCALE"),
    Cmd(Icons.Rounded.OpenInFull, "Растянуть", "_STRETCH"),
    Cmd(Icons.AutoMirrored.Rounded.CallSplit, "Расчленить", "_EXPLODE"),
    Cmd(Icons.Rounded.DeleteOutline, "Стереть", "_ERASE"),
)
private val ANNOTATE = listOf(
    Cmd(Icons.Rounded.Straighten, "Размер", "_DIM"),
    Cmd(Icons.Rounded.TextFields, "Текст", "_MTEXT"),
    Cmd(Icons.Rounded.SquareFoot, "Измерить", "_DIST"),
)

/** AutoCAD 2D: pan = held wheel, zoom = wheel. */
private val CAD_NAV = NavProfile("autocad2d", "AutoCAD", orbit = Chord("shift", 'm'), pan = Chord("", 'm'))

private enum class Pane(val title: String) { Commands("Команды"), Numbers("Числа"), View("Вид") }

/**
 * The phone as the drafter's left hand: the right hand stays on the real mouse, the phone does what the
 * left hand usually reaches the keyboard for — commands, typed distances, Esc/Enter, drafting aids, view.
 */
@Composable
fun Cad2DScreen(vm: AppViewModel) {
    var pane by rememberSaveable { mutableStateOf(Pane.Commands) }
    var input by remember { mutableStateOf("") }
    var last by remember { mutableStateOf<String?>(null) }

    fun run(command: String, label: String? = null) {
        vm.client.text(command)
        vm.client.key("enter")
        vm.haptics.click()
        input = ""
        if (label != null) last = label
    }
    fun key(k: String) { vm.client.key(k); vm.haptics.click() }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        // Drafting aids (function keys) — toggles in AutoCAD; the PC shows their state.
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Aid("Привязка", "F3") { key("f3") }
            Aid("Орто", "F8") { key("f8") }
            Aid("Полярн.", "F10") { key("f10") }
            Aid("Дин.ввод", "F12") { key("f12") }
        }
        Spacer(Modifier.height(10.dp))
        Segmented(Pane.entries, pane, { pane = it; vm.haptics.tick() }, Modifier.fillMaxWidth()) { p, sel ->
            Text(p.title, style = MaterialTheme.typography.labelLarge, color = if (sel) Brand.Graphite else Brand.Grey)
        }
        Spacer(Modifier.height(10.dp))

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (pane) {
                Pane.Commands -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    CmdGroup("Рисование", DRAW) { run(it.command, it.label) }
                    CmdGroup("Редактирование", MODIFY) { run(it.command, it.label) }
                    CmdGroup("Оформление", ANNOTATE) { run(it.command, it.label) }
                    Spacer(Modifier.height(4.dp))
                }
                Pane.Numbers -> NumberPad(
                    input = input,
                    onType = { s -> vm.client.text(s); input += s; vm.haptics.tick() },
                    onBackspace = {
                        vm.client.key("backspace"); vm.haptics.tick()
                        if (input.isNotEmpty()) input = input.dropLast(1)
                    },
                )
                Pane.View -> ViewPane(vm) { cmd -> run(cmd) }
            }
        }

        Spacer(Modifier.height(10.dp))
        // Always at hand: the two keys a drafter presses most, plus undo/redo.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PadKey(Modifier.weight(1f), label = "Esc", height = 60.dp, onClick = { key("esc"); input = "" })
            PadKey(Modifier.weight(1f), icon = Icons.AutoMirrored.Rounded.Undo, height = 60.dp, onClick = { key("ctrl+z") })
            PadKey(Modifier.weight(1f), icon = Icons.AutoMirrored.Rounded.Redo, height = 60.dp, onClick = { key("ctrl+y") })
            PadKey(Modifier.weight(2f), icon = Icons.AutoMirrored.Rounded.KeyboardReturn, label = "Enter", accent = true, height = 60.dp,
                onClick = { key("enter"); input = "" })
        }
        Text(
            last?.let { "Последняя команда: $it · Enter на пустой строке повторит её" } ?: "Курсор — в окне чертежа на ПК",
            style = MaterialTheme.typography.labelSmall, color = Brand.GreyDim, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp), textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun RowScope.Aid(label: String, fkey: String, onClick: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val click by rememberUpdatedState(onClick)
    val scale by animateFloatAsState(if (pressed) 0.94f else 1f, spring(dampingRatio = 0.55f, stiffness = 900f), label = "s")
    Column(
        Modifier.weight(1f).height(50.dp).scale(scale).clip(RoundedCornerShape(14.dp))
            .background(if (pressed) Brand.Line else Brand.Dark)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    val up = waitForUpOrCancellation()
                    pressed = false
                    if (up != null) click()
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Brand.Bone, maxLines = 1)
        Text(fkey, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = Brand.AccentLight)
    }
}

@Composable
private fun CmdGroup(title: String, items: List<Cmd>, onRun: (Cmd) -> Unit) {
    Label(title, modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 8.dp))
    items.chunked(3).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
            row.forEach { c -> CmdTile(c, Modifier.weight(1f)) { onRun(c) } }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun CmdTile(cmd: Cmd, modifier: Modifier, onClick: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val click by rememberUpdatedState(onClick)
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, spring(dampingRatio = 0.55f, stiffness = 900f), label = "s")
    Column(
        modifier.height(76.dp).scale(scale).clip(RoundedCornerShape(18.dp))
            .background(if (pressed) Brand.Surface else Brand.Dark)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    val up = waitForUpOrCancellation()
                    pressed = false
                    if (up != null) click()
                }
            }
            .padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(cmd.icon, null, tint = Brand.AccentLight, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(6.dp))
        Text(cmd.label, style = MaterialTheme.typography.labelMedium, color = Brand.Bone, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Distances, coordinates and angles: @ for relative, < for polar, comma between X and Y. */
@Composable
private fun NumberPad(input: String, onType: (String) -> Unit, onBackspace: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(18.dp)).background(Brand.Dark)
                .border(1.dp, if (input.isNotEmpty()) Brand.Accent.copy(alpha = 0.6f) else Brand.Line, RoundedCornerShape(18.dp))
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (input.isEmpty()) Text("Длина, координаты: 1480 · @500,0 · @1000<45", color = Brand.GreyDim,
                style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            else Text(input, color = Brand.Bone, style = MaterialTheme.typography.headlineSmall, maxLines = 1)
        }
        Spacer(Modifier.height(8.dp))
        val rows = listOf(
            listOf("7", "8", "9", "@"),
            listOf("4", "5", "6", "<"),
            listOf("1", "2", "3", ","),
            listOf("-", "0", ".", "⌫"),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { row ->
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { k ->
                        val digit = k[0].isDigit()
                        PadKey(
                            Modifier.weight(1f).fillMaxSize(), label = k, height = 56.dp,
                            color = if (digit) Brand.Dark else Brand.Surface,
                            onClick = { if (k == "⌫") onBackspace() else onType(k) },
                        )
                    }
                }
            }
        }
    }
}

/** One finger aims the cursor (AutoCAD zooms around it), tap clicks, two fingers pan, pinch zooms in whole notches. */
@Composable
private fun ViewPane(vm: AppViewModel, run: (String) -> Unit) {
    val density = LocalDensity.current.density
    val view = remember { ViewState() }
    val engine = remember(vm) { NavEngine(vm, view, profileOf = { CAD_NAV }, notchZoom = true) }
    DisposableEffect(Unit) { onDispose { engine.end() } }
    // Apostrophe = transparent command: works even in the middle of another command.
    val extents = "'_ZOOM _E"
    Column(Modifier.fillMaxSize()) {
        // Buttons on top, in mouse order: left · wheel · right. All can be held (LMB = window select, wheel = pan).
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PadKey(Modifier.weight(2f), label = "ЛКМ", height = 56.dp,
                onPress = { vm.client.down('l'); vm.haptics.click() }, onRelease = { vm.client.up('l') })
            PadKey(Modifier.weight(1f), icon = Icons.Rounded.Mouse, height = 56.dp,
                onPress = { vm.client.down('m'); vm.haptics.click() }, onRelease = { vm.client.up('m') })
            PadKey(Modifier.weight(2f), label = "ПКМ", height = 56.dp,
                onPress = { vm.client.down('r'); vm.haptics.click() }, onRelease = { vm.client.up('r') })
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brand.Dark)
                .border(1.dp, if (view.active != null) Brand.Accent.copy(alpha = 0.7f) else Brand.Line.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
                .navGestures(engine, density, oneFinger = "cursor", onTap = { fingers ->
                    // Tap = left click (two quick taps = AutoCAD double-click), two-finger tap = right click.
                    vm.client.click(if (fingers >= 2) 'r' else 'l'); vm.haptics.click()
                }),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                when (view.active) {
                    "pan" -> "Панорама"
                    "zoom" -> "Масштаб вокруг курсора"
                    else -> "1 палец — курсор · тап — клик · тап двумя — правый клик\n2 пальца — двигать чертёж · щипок — масштаб вокруг курсора"
                },
                color = if (view.active != null) Brand.AccentLight else Brand.GreyDim,
                style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PadKey(Modifier.weight(1f), label = "Показать всё", height = 48.dp, onClick = { run(extents) })
            PadKey(Modifier.weight(1f), label = "Пред. вид", height = 48.dp, onClick = { run("'_ZOOM _P") })
            PadKey(Modifier.weight(1f), label = "Регенерация", height = 48.dp, onClick = { run("_REGEN") })
        }
    }
}
