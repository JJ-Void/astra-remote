package ru.astra.remote.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import ru.astra.remote.AppViewModel
import ru.astra.remote.Tab
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Architecture
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ru.astra.remote.Tool
import ru.astra.remote.net.ConnState
import ru.astra.remote.ui.components.StatusDot
import ru.astra.remote.ui.theme.Brand

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemoteScreen(vm: AppViewModel) {
    val state by vm.client.state.collectAsState()
    val latency by vm.client.latency.collectAsState()
    var toolsSheet by remember { mutableStateOf(false) }
    BackHandler(enabled = vm.tool != null) { vm.tool = null }
    BackHandler(enabled = vm.tool == null && vm.tab != Tab.Touchpad) { vm.tab = Tab.Touchpad }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        // Top bar
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(if (state == ConnState.Connected) Brand.Accent else Brand.Red)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when (state) {
                            ConnState.Connected -> if (latency > 0) "В сети · $latency мс" else "В сети"
                            ConnState.Reconnecting -> "Связь потеряна, восстанавливаем…"
                            else -> "Подключение…"
                        },
                        style = MaterialTheme.typography.labelMedium, color = Brand.Grey,
                    )
                }
                Text(vm.current?.name ?: "", style = MaterialTheme.typography.titleLarge, color = Brand.Bone, maxLines = 1)
            }
            // Secondary, professional modes live here — not among the everyday tabs.
            Row(
                Modifier.clip(RoundedCornerShape(14.dp))
                    .background(if (vm.tool != null) Brand.Accent else Brand.Dark)
                    .clickable { toolsSheet = true; vm.haptics.tick() }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val fg = if (vm.tool != null) Brand.Graphite else Brand.Bone
                Icon(Icons.Rounded.Handyman, null, tint = if (vm.tool != null) Brand.Graphite else Brand.Accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Инструменты", style = MaterialTheme.typography.labelLarge, color = fg)
            }
            IconButton(onClick = { vm.showSettings = true }) { Icon(Icons.Rounded.Settings, "Настройки", tint = Brand.Grey) }
        }

        val tool = vm.tool
        if (tool != null) {
            ToolHost(vm, tool)
            return@Column
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            AnimatedContent(vm.tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "tab") { tab ->
                when (tab) {
                    Tab.Touchpad -> TouchpadScreen(vm)
                    Tab.Keyboard -> KeyboardScreen(vm)
                    Tab.Media -> MediaScreen(vm)
                    Tab.System -> SystemScreen(vm)
                }
            }
        }

        // While typing, the tab bar would sit between the key row and the phone keyboard — hide it.
        if (!(vm.tab == Tab.Keyboard && WindowInsets.isImeVisible)) BottomBar(vm)
    }
    if (toolsSheet) ToolsSheet(vm) { toolsSheet = false }
}

@Composable
private fun ColumnScope.ToolHost(vm: AppViewModel, tool: Tool) {
    // Tool header: clearly a separate mode with a way back.
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { vm.tool = null; vm.haptics.tick() }) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Закрыть инструмент", tint = Brand.Bone)
        }
        Column(Modifier.weight(1f)) {
            Text("Инструмент", style = MaterialTheme.typography.labelSmall, color = Brand.Grey)
            Text(TOOLS.first { it.tool == tool }.title, style = MaterialTheme.typography.titleMedium, color = Brand.Bone)
        }
    }
    Box(Modifier.weight(1f).fillMaxWidth()) {
        when (tool) {
            Tool.Nav3D -> Nav3DScreen(vm)
            Tool.Cad2D -> Cad2DScreen(vm)
        }
    }
}

private data class ToolInfo(val tool: Tool, val icon: ImageVector, val title: String, val subtitle: String)

private val TOOLS = listOf(
    ToolInfo(Tool.Nav3D, Icons.Rounded.ViewInAr, "3D-навигация",
        "Вращать, двигать и приближать модели. Archicad, Revit, Blender, SketchUp и др."),
    ToolInfo(Tool.Cad2D, Icons.Rounded.Architecture, "Чертёж 2D",
        "Левая рука в AutoCAD: команды, ввод размеров, Esc/Enter, привязки, панорама и зум."),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ToolsSheet(vm: AppViewModel, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Brand.Graphite) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Text("Инструменты", style = MaterialTheme.typography.headlineSmall, color = Brand.Bone,
                modifier = Modifier.padding(start = 4.dp))
            Text("Режимы для работы в профессиональных программах", style = MaterialTheme.typography.bodySmall,
                color = Brand.Grey, modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 14.dp))
            TOOLS.forEach { t ->
                val active = vm.tool == t.tool
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(22.dp))
                        .background(if (active) Brand.Surface else Brand.Dark)
                        .clickable { vm.tool = t.tool; vm.haptics.click(); onDismiss() }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(Brand.AccentDeep.copy(alpha = 0.6f)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(t.icon, null, tint = Brand.AccentLight) }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t.title, style = MaterialTheme.typography.titleMedium, color = Brand.Bone)
                        Text(t.subtitle, style = MaterialTheme.typography.bodySmall, color = Brand.Grey)
                    }
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = if (active) Brand.Accent else Brand.Grey)
                }
            }
        }
    }
}

@Composable
private fun BottomBar(vm: AppViewModel) {
    val items = listOf(
        Triple(Tab.Touchpad, Icons.Rounded.TouchApp, "Тачпад"),
        Triple(Tab.Keyboard, Icons.Rounded.Keyboard, "Клавиши"),
        Triple(Tab.Media, Icons.Rounded.MusicNote, "Медиа"),
        Triple(Tab.System, Icons.Rounded.PowerSettingsNew, "Система"),
    )
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(24.dp)).background(Brand.Dark).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items.forEach { (tab, icon, label) ->
            NavItem(icon, label, vm.tab == tab, Modifier.weight(1f)) {
                if (vm.tab != tab) { vm.tab = tab; vm.haptics.tick() }
            }
        }
    }
}

@Composable
private fun NavItem(icon: ImageVector, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) Brand.Accent else Brand.Dark, label = "nav")
    val fg = if (selected) Brand.Graphite else Brand.Grey
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(bg)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = fg, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = fg)
    }
}
