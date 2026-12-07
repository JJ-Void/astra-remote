package ru.astra.remote.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Monitor
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import ru.astra.remote.AppViewModel
import ru.astra.remote.ui.components.ActionTile
import ru.astra.remote.ui.components.BrandCard
import ru.astra.remote.ui.components.Label
import ru.astra.remote.ui.components.PadKey
import ru.astra.remote.ui.theme.Brand

private data class Action(val icon: ImageVector, val label: String, val danger: Boolean = false, val run: () -> Unit)

/** Ordered by how often things are used: windows → presentation → power (rare, destructive, last). */
@Composable
fun SystemScreen(vm: AppViewModel) {
    var confirm by remember { mutableStateOf<String?>(null) }
    var pendingPower by remember { mutableStateOf(false) }

    fun k(c: String) { vm.client.key(c); vm.haptics.click() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Group("Окна")
        Grid(
            listOf(
                Action(Icons.Rounded.SwapHoriz, "Переключить") { k("alt+tab") },
                Action(Icons.Rounded.ViewCarousel, "Все окна") { k("win+tab") },
                Action(Icons.Rounded.Dashboard, "Рабочий стол") { k("win+d") },
                Action(Icons.Rounded.Close, "Закрыть окно") { k("alt+f4") },
                Action(Icons.Rounded.Fullscreen, "Полный экран") { k("f11") },
                Action(Icons.Rounded.Screenshot, "Скриншот") { k("win+shift+s") },
                Action(Icons.Rounded.FolderOpen, "Проводник") { k("win+e") },
                Action(Icons.Rounded.DesktopWindows, "Диспетчер задач") { k("ctrl+shift+esc") },
            ),
        )

        Group("Презентация")
        BrandCard(radius = 24.dp, padding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PadKey(Modifier.weight(1f), icon = Icons.Rounded.ChevronLeft, height = 80.dp, radius = 20.dp,
                    color = Brand.Surface, onClick = { k("left") })
                PadKey(Modifier.weight(1f), icon = Icons.Rounded.ChevronRight, accent = true, height = 80.dp, radius = 20.dp,
                    onClick = { k("right") })
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PadKey(Modifier.weight(1f), icon = Icons.Rounded.Slideshow, label = "Начать", height = 48.dp,
                    color = Brand.Surface, onClick = { k("f5") })
                PadKey(Modifier.weight(1f), label = "Завершить", height = 48.dp,
                    color = Brand.Surface, onClick = { k("esc") })
            }
        }

        Group("Питание")
        Grid(
            listOf(
                Action(Icons.Rounded.Lock, "Заблокировать") { vm.client.power("lock"); vm.haptics.click() },
                Action(Icons.Rounded.Monitor, "Погасить экран") { vm.client.power("off"); vm.haptics.click() },
                Action(Icons.Rounded.Bedtime, "Сон") { confirm = "sleep" },
                Action(Icons.Rounded.RestartAlt, "Перезагрузка", danger = true) { confirm = "restart" },
                Action(Icons.Rounded.PowerSettingsNew, "Выключение", danger = true) { confirm = "shutdown" },
            ),
        )
        if (pendingPower) {
            PadKey(Modifier.fillMaxWidth(), icon = Icons.Rounded.Timer, label = "Отменить выключение", accent = true, height = 56.dp,
                onClick = { vm.client.power("cancel"); pendingPower = false; vm.haptics.click() })
        }
        Spacer(Modifier.height(24.dp))
    }

    confirm?.let { action ->
        val title = when (action) { "sleep" -> "Перевести ПК в сон?"; "restart" -> "Перезагрузить ПК?"; else -> "Выключить ПК?" }
        val note = if (action == "sleep") "Связь с телефоном прервётся до пробуждения."
        else "У вас будет 15 секунд, чтобы отменить."
        AlertDialog(
            onDismissRequest = { confirm = null },
            containerColor = Brand.Dark,
            title = { Text(title, style = MaterialTheme.typography.headlineSmall, color = Brand.Bone) },
            text = { Text(note, color = Brand.Grey) },
            confirmButton = {
                TextButton(onClick = {
                    vm.client.power(action)
                    vm.haptics.heavy()
                    if (action != "sleep") pendingPower = true
                    confirm = null
                }) { Text("Да", color = if (action == "sleep") Brand.Accent else Brand.Red) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Отмена", color = Brand.Grey) } },
        )
    }
}

@Composable
private fun Group(title: String) {
    Label(title, modifier = Modifier.padding(top = 18.dp, bottom = 10.dp, start = 4.dp))
}

@Composable
private fun Grid(items: List<Action>) {
    items.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 10.dp)) {
            row.forEach { a -> ActionTile(a.icon, a.label, Modifier.weight(1f), danger = a.danger, onClick = a.run) }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}
