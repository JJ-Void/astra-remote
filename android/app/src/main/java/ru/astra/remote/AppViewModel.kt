package ru.astra.remote

import android.app.Application
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.astra.remote.data.Prefs
import ru.astra.remote.data.SavedPc
import ru.astra.remote.net.ConnState
import ru.astra.remote.net.ConnectResult
import ru.astra.remote.net.Discovery
import ru.astra.remote.net.FoundPc
import ru.astra.remote.net.RemoteClient
import ru.astra.remote.ui.Haptics

enum class Tab { Touchpad, Nav3D, Keyboard, Media, System, Gamepad }

data class PinRequest(val pc: SavedPc, val error: String? = null)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val prefs = Prefs(app)
    val haptics = Haptics(app)
    val client = RemoteClient(viewModelScope)

    var found by mutableStateOf<List<FoundPc>>(emptyList()); private set
    var scanning by mutableStateOf(false); private set
    var connectingTo by mutableStateOf<SavedPc?>(null); private set
    var current by mutableStateOf<SavedPc?>(null); private set
    var pinRequest by mutableStateOf<PinRequest?>(null); private set
    var message by mutableStateOf<String?>(null)
    var tab by mutableStateOf(Tab.Touchpad)
    var showSettings by mutableStateOf(false)

    private var scanJob: Job? = null
    private var autoTried = false

    private val deviceName: String
        get() = runCatching {
            Settings.Global.getString(getApplication<Application>().contentResolver, "device_name")
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "${Build.MANUFACTURER} ${Build.MODEL}"

    init {
        // Reacts only to changes, so a tab picked by hand is left alone.
        viewModelScope.launch {
            client.gameMode.collect { active ->
                if (active) tab = Tab.Gamepad
                else if (tab == Tab.Gamepad) tab = Tab.Touchpad
            }
        }
        viewModelScope.launch {
            client.authLost.collect { lost ->
                val pc = current
                if (lost && pc != null) {
                    prefs.setToken(pc.host, null)
                    client.close(sendBye = false)
                    current = null
                    pinRequest = PinRequest(pc, "Компьютер забыл этот телефон — введите PIN заново")
                }
            }
        }
    }

    fun onStart() {
        haptics.enabled = prefs.haptics
        if (current == null && connectingTo == null) {
            val last = prefs.lastPc
            if (!autoTried && prefs.autoConnect && last != null && prefs.token(last.host) != null) {
                autoTried = true
                connect(last)
            }
            scan()
        }
    }

    fun scan() {
        if (scanJob?.isActive == true) return
        scanJob = viewModelScope.launch {
            scanning = true
            val result = Discovery.scan()
            found = result
            scanning = false
            // A single PC that we already know: connect right away.
            if (current == null && connectingTo == null && result.size == 1) {
                val pc = result[0]
                if (prefs.token(pc.host) != null && prefs.autoConnect) connect(SavedPc(pc.host, pc.port, pc.name))
            }
        }
    }

    fun connect(pc: SavedPc, pin: String? = null) {
        if (connectingTo != null) return
        connectingTo = pc
        viewModelScope.launch {
            val token = if (pin == null) prefs.token(pc.host) else null
            if (pin == null && token == null) {
                connectingTo = null
                pinRequest = PinRequest(pc)
                return@launch
            }
            val result = client.connect(pc.host, pc.port, token, pin, deviceName)
            connectingTo = null
            when (result) {
                is ConnectResult.Ok -> {
                    val saved = pc.copy(name = result.pcName.ifBlank { pc.name })
                    prefs.setToken(pc.host, result.token)
                    prefs.lastPc = saved
                    current = saved
                    pinRequest = null
                    haptics.double()
                    client.volume("get")
                }
                ConnectResult.NeedPin -> { prefs.setToken(pc.host, null); pinRequest = PinRequest(pc) }
                ConnectResult.WrongPin -> pinRequest = PinRequest(pc, "Неверный PIN")
                ConnectResult.Blocked -> pinRequest = PinRequest(pc, "Слишком много попыток. Подождите минуту")
                ConnectResult.Unreachable -> {
                    pinRequest = null
                    message = "${pc.name} не отвечает. Проверьте, что Astra Remote запущен на ПК и вы в одной Wi‑Fi сети"
                }
            }
        }
    }

    fun connectManual(input: String) {
        val text = input.trim()
        if (text.isEmpty()) return
        val host = text.substringBefore(':')
        val port = text.substringAfter(':', "39500").toIntOrNull() ?: 39500
        connect(SavedPc(host, port, host))
    }

    fun submitPin(pin: String) {
        val req = pinRequest ?: return
        connect(req.pc, pin)
    }

    fun dismissPin() { pinRequest = null }

    fun disconnect() {
        client.close()
        current = null
        autoTried = true
        scan()
    }

    fun forgetCurrent() {
        val pc = current ?: return
        prefs.setToken(pc.host, null)
        if (prefs.lastPc?.host == pc.host) prefs.lastPc = null
        disconnect()
        showSettings = false
    }

    val connected: Boolean get() = current != null

    /** Waits a little for Wi-Fi to come back before giving up (used after resume). */
    fun ensureAlive() {
        val pc = current ?: return
        viewModelScope.launch {
            delay(5000)
            if (current == pc && client.state.value == ConnState.Idle) connect(pc)
        }
    }

    override fun onCleared() {
        client.close()
    }
}
