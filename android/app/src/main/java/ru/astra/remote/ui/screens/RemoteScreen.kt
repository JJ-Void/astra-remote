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
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.SportsEsports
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
import ru.astra.remote.net.ConnState
import ru.astra.remote.ui.components.StatusDot
import ru.astra.remote.ui.theme.Brand

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemoteScreen(vm: AppViewModel) {
    val state by vm.client.state.collectAsState()
    val latency by vm.client.latency.collectAsState()
    BackHandler(enabled = vm.tab != Tab.Touchpad) { vm.tab = Tab.Touchpad }

    // The gamepad takes the whole screen, in landscape.
    if (vm.tab == Tab.Gamepad) {
        GamepadScreen(vm)
        return
    }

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
            IconButton(onClick = { vm.showSettings = true }) { Icon(Icons.Rounded.Settings, "Настройки", tint = Brand.Grey) }
        }

        // One place for the everyday things, so there is no need to change tabs.
        if (vm.tab == Tab.Touchpad) QuickBar(vm)
        if (vm.tab in MORE) MoreSwitch(vm)

        Box(Modifier.weight(1f).fillMaxWidth()) {
            AnimatedContent(vm.tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "tab") { tab ->
                when (tab) {
                    Tab.Touchpad -> TouchpadScreen(vm)
                    Tab.Nav3D -> Nav3DScreen(vm)
                    Tab.Keyboard -> KeyboardScreen(vm)
                    Tab.Media -> MediaScreen(vm)
                    Tab.System -> SystemScreen(vm)
                    Tab.Gamepad -> Unit
                }
            }
        }

        // While typing, the tab bar would sit between the key row and the phone keyboard — hide it.
        if (!(vm.tab == Tab.Keyboard && WindowInsets.isImeVisible)) BottomBar(vm)
    }
}

private val MORE = listOf(Tab.Media, Tab.System, Tab.Nav3D)

@Composable
private fun QuickBar(vm: AppViewModel) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Quick(Icons.Rounded.Keyboard, "Клавиатура", Modifier.weight(1f)) { vm.tab = Tab.Keyboard }
        Quick(Icons.Rounded.VolumeDown, "Тише", Modifier.weight(1f)) { vm.client.volume("down") }
        Quick(Icons.Rounded.PlayArrow, "Пауза", Modifier.weight(1f)) { vm.client.media("play") }
        Quick(Icons.Rounded.VolumeUp, "Громче", Modifier.weight(1f)) { vm.client.volume("up") }
    }
}

@Composable
private fun Quick(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(16.dp)).background(Brand.Dark)
            .clickable(onClick = onClick).padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = Brand.Bone) }
}

@Composable
private fun MoreSwitch(vm: AppViewModel) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Tab.Media to "Медиа", Tab.System to "Система", Tab.Nav3D to "3D").forEach { (tab, label) ->
            val on = vm.tab == tab
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                    .background(if (on) Brand.Accent else Brand.Dark)
                    .clickable { vm.tab = tab }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, color = if (on) Brand.Graphite else Brand.Grey, style = MaterialTheme.typography.labelLarge) }
        }
    }
}

@Composable
private fun BottomBar(vm: AppViewModel) {
    val items = listOf(
        Triple(Tab.Touchpad, Icons.Rounded.TouchApp, "Пульт"),
        Triple(Tab.Gamepad, Icons.Rounded.SportsEsports, "Игра"),
        Triple(Tab.Media, Icons.Rounded.MoreHoriz, "Ещё"),
    )
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(24.dp)).background(Brand.Dark).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items.forEach { (tab, icon, label) ->
            val selected = when (tab) {
                Tab.Media -> vm.tab in MORE
                Tab.Touchpad -> vm.tab == Tab.Touchpad || vm.tab == Tab.Keyboard
                else -> vm.tab == tab
            }
            NavItem(icon, label, selected, Modifier.weight(1f)) {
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
