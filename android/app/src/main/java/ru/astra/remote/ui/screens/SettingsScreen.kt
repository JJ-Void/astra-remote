package ru.astra.remote.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.astra.remote.AppViewModel
import ru.astra.remote.BuildConfig
import ru.astra.remote.ui.components.BrandCard
import ru.astra.remote.ui.components.Eyebrow
import ru.astra.remote.ui.components.PadKey
import ru.astra.remote.ui.components.SectionTitle
import ru.astra.remote.ui.components.SettingSlider
import ru.astra.remote.ui.components.SettingSwitch
import ru.astra.remote.ui.theme.Brand
import java.util.Locale

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val p = vm.prefs
    BackHandler { vm.showSettings = false }
    fun x(v: Float) = String.format(Locale.US, "×%.1f", v)

    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.showSettings = false }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад", tint = Brand.Bone)
            }
            Eyebrow("02", "Настройки")
        }
        Spacer(Modifier.height(4.dp))
        Text("Настройки", style = MaterialTheme.typography.headlineLarge, color = Brand.Bone)
        Spacer(Modifier.height(20.dp))

        SectionTitle("Тачпад")
        BrandCard {
            SettingSlider("Чувствительность", p.sensitivity, 0.3f..3f, x(p.sensitivity)) { p.sensitivity = it }
            SettingSlider("Ускорение", p.acceleration, 0f..1.5f, x(p.acceleration)) { p.acceleration = it }
            SettingSlider("Скорость прокрутки", p.scrollSpeed, 0.3f..3f, x(p.scrollSpeed)) { p.scrollSpeed = it }
            SettingSwitch("Естественная прокрутка", "Как на телефоне: контент следует за пальцами",
                p.naturalScroll) { p.naturalScroll = it }
        }

        Spacer(Modifier.height(20.dp))
        SectionTitle("Аэромышь")
        BrandCard {
            SettingSlider("Чувствительность", p.airSensitivity, 0.3f..3f, x(p.airSensitivity)) { p.airSensitivity = it }
            SettingSwitch("Двигать только при касании", "Курсор движется, пока палец на тачпаде",
                p.airHoldToMove) { p.airHoldToMove = it }
        }

        Spacer(Modifier.height(20.dp))
        SectionTitle("3D-навигация")
        BrandCard {
            SettingSlider("Скорость вращения", p.orbitSensitivity, 0.3f..3f, x(p.orbitSensitivity)) { p.orbitSensitivity = it }
            SettingSwitch("Инвертировать масштаб", "Если щипок приближает не в ту сторону", p.invertZoom) { p.invertZoom = it }
        }

        Spacer(Modifier.height(20.dp))
        SectionTitle("Отклик и экран")
        BrandCard {
            SettingSwitch("Виброотклик", "Клики, щелчки прокрутки, перетаскивание", p.haptics) {
                p.haptics = it; vm.haptics.enabled = it; if (it) vm.haptics.click()
            }
            HorizontalDivider(color = Brand.Line)
            SettingSwitch("Не гасить экран", "Пока открыт пульт", p.keepScreenOn) { p.keepScreenOn = it }
            HorizontalDivider(color = Brand.Line)
            SettingSwitch("Кнопки громкости → ПК", "Качелька громкости телефона меняет звук компьютера",
                p.volumeKeys) { p.volumeKeys = it }
        }

        Spacer(Modifier.height(20.dp))
        SectionTitle("Подключение")
        BrandCard {
            SettingSwitch("Автоподключение", "Сразу подключаться к последнему ПК при запуске", p.autoConnect) { p.autoConnect = it }
        }
        Spacer(Modifier.height(10.dp))
        PadKey(Modifier.fillMaxWidth(), icon = Icons.Rounded.Tune, label = "Сбросить чувствительность", height = 52.dp,
            onClick = { p.resetTuning(); vm.haptics.click() })
        if (vm.current != null) {
            Spacer(Modifier.height(10.dp))
            PadKey(Modifier.fillMaxWidth(), icon = Icons.Rounded.LinkOff, label = "Отключиться от ${vm.current?.name}", height = 52.dp,
                onClick = { vm.disconnect(); vm.showSettings = false; vm.haptics.click() })
            Spacer(Modifier.height(10.dp))
            PadKey(Modifier.fillMaxWidth(), icon = Icons.Rounded.DeleteOutline, label = "Забыть этот ПК", height = 52.dp,
                onClick = { vm.forgetCurrent() })
        }

        Spacer(Modifier.height(24.dp))
        Text("Astra Remote ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall, color = Brand.GreyDim,
            modifier = Modifier.padding(bottom = 24.dp))
    }
}
