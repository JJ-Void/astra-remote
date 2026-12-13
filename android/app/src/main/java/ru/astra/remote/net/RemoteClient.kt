package ru.astra.remote.net

import android.os.SystemClock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

enum class ConnState { Idle, Connecting, Connected, Reconnecting }

data class VolumeState(val level: Int, val muted: Boolean)

sealed interface ConnectResult {
    data class Ok(val token: String, val pcName: String) : ConnectResult
    data object NeedPin : ConnectResult
    data object WrongPin : ConnectResult
    data object Blocked : ConnectResult
    data object Unreachable : ConnectResult
}

/**
 * UDP client. Pointer moves are fire-and-forget; everything else goes through a single ordered
 * queue with ack + resend, so button down/up can never arrive swapped or get lost.
 */
class RemoteClient(private val scope: CoroutineScope) {
    private val _state = MutableStateFlow(ConnState.Idle)
    val state: StateFlow<ConnState> = _state
    private val _latency = MutableStateFlow(-1)
    val latency: StateFlow<Int> = _latency
    private val _volume = MutableStateFlow<VolumeState?>(null)
    val volume: StateFlow<VolumeState?> = _volume
    /** Emits when the server forgot us (token revoked). */
    val authLost = MutableStateFlow(false)

    /** True while a game is focused on the PC. */
    val gameMode = MutableStateFlow(false)
    /** True when the PC has no gamepad driver. */
    val padMissing = MutableStateFlow(false)

    @Volatile private var socket: DatagramSocket? = null
    @Volatile private var token: String = ""
    private val seq = AtomicInteger(1)
    private val acks = ConcurrentHashMap<Int, CompletableDeferred<Unit>>()
    @Volatile private var handshake: CompletableDeferred<String>? = null
    private var fast = Channel<String>(256, BufferOverflow.DROP_OLDEST)
    private var reliable = Channel<Pair<String, (() -> Unit)?>>(128, BufferOverflow.DROP_OLDEST)
    private val jobs = mutableListOf<Job>()
    @Volatile private var lastPong = 0L

    suspend fun connect(host: String, port: Int, savedToken: String?, pin: String?, deviceName: String): ConnectResult =
        withContext(Dispatchers.IO) {
            close(sendBye = false)
            _state.value = ConnState.Connecting
            val sock = try {
                DatagramSocket().apply {
                    connect(InetSocketAddress(InetAddress.getByName(host), port))
                    soTimeout = 0
                }
            } catch (e: Exception) {
                _state.value = ConnState.Idle
                return@withContext ConnectResult.Unreachable
            }
            socket = sock
            fast = Channel(256, BufferOverflow.DROP_OLDEST)
            reliable = Channel(128, BufferOverflow.DROP_OLDEST)
            jobs += scope.launch(Dispatchers.IO) { receiveLoop(sock) }

            val request = when {
                pin != null -> "H|$pin|${deviceName.replace('|', ' ')}"
                savedToken != null -> "A|$savedToken"
                else -> null
            }
            if (request == null) {
                close(false); return@withContext ConnectResult.NeedPin
            }
            var reply: String? = null
            for (attempt in 0 until 4) {
                val hs = CompletableDeferred<String>()
                handshake = hs
                rawSend(sock, request)
                reply = withTimeoutOrNull(700L) { hs.await() }
                if (reply != null) break
            }
            handshake = null
            val result = when {
                reply == null -> ConnectResult.Unreachable
                reply.startsWith("OK|") -> {
                    val parts = reply.split("|")
                    ConnectResult.Ok(parts.getOrElse(1) { "" }, parts.getOrElse(2) { host })
                }
                reply == "ERR|pin" -> ConnectResult.WrongPin
                reply == "ERR|blocked" -> ConnectResult.Blocked
                else -> ConnectResult.NeedPin
            }
            if (result is ConnectResult.Ok) {
                token = result.token
                authLost.value = false
                lastPong = SystemClock.elapsedRealtime()
                _state.value = ConnState.Connected
                jobs += scope.launch(Dispatchers.IO) { fastLoop(sock) }
                jobs += scope.launch(Dispatchers.IO) { reliableLoop(sock) }
                jobs += scope.launch(Dispatchers.IO) { pingLoop() }
            } else {
                close(false)
            }
            result
        }

    fun close(sendBye: Boolean = true) {
        val sock = socket
        if (sendBye && sock != null && token.isNotEmpty()) {
            val msg = "$token 0 bye"
            Thread { runCatching { rawSend(sock, msg) }; runCatching { sock.close() } }.start()
        } else {
            runCatching { sock?.close() }
        }
        socket = null
        jobs.forEach { it.cancel() }
        jobs.clear()
        acks.clear()
        token = ""
        _state.value = ConnState.Idle
        _latency.value = -1
        gameMode.value = false
        padMissing.value = false
    }

    // ------------------------------------------------------------- sending
    /** Fire-and-forget (moves, scroll). */
    fun sendFast(cmd: String) {
        if (token.isEmpty()) return
        fast.trySend("$token 0 $cmd")
    }

    /** Ordered, acknowledged delivery (clicks, keys, text, volume...). [onAck] runs on an IO thread. */
    fun send(cmd: String, onAck: (() -> Unit)? = null) {
        if (token.isEmpty()) return
        reliable.trySend(cmd to onAck)
    }

    /** Hold a modifier+button drag on the PC (3D orbit / pan). Moves sent after [onReady] are part of it. */
    fun chordBegin(wire: String, onReady: () -> Unit) = send("g b $wire", onReady)
    fun chordEnd() = send("g e")

    fun move(dx: Float, dy: Float) = sendFast("m ${fmt(dx)} ${fmt(dy)}")
    fun scroll(v: Float, h: Float) = sendFast("s ${fmt(v)} ${fmt(h)}")
    fun click(btn: Char) = send("c $btn")
    fun down(btn: Char) = send("d $btn")
    fun up(btn: Char) = send("u $btn")
    fun key(combo: String) = send("k $combo")
    fun text(text: String) { if (text.isNotEmpty()) send("t $text") }
    fun volume(action: String) = send("v $action")
    fun media(action: String) = send("media $action")
    fun power(action: String) = send("p $action")

    fun gamepad(lx: Int, ly: Int, rx: Int, ry: Int, lt: Int, rt: Int, buttons: Int, keys: Boolean) =
        sendFast("gp $lx $ly $rx $ry $lt $rt $buttons ${if (keys) 1 else 0}")

    private fun fmt(v: Float) = String.format(Locale.US, "%.2f", v)

    private fun rawSend(sock: DatagramSocket, text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        sock.send(DatagramPacket(bytes, bytes.size))
    }

    private suspend fun fastLoop(sock: DatagramSocket) {
        for (msg in fast) {
            runCatching { rawSend(sock, msg) }
        }
    }

    private suspend fun reliableLoop(sock: DatagramSocket) {
        for ((cmd, onAck) in reliable) {
            val n = seq.getAndIncrement()
            val ack = CompletableDeferred<Unit>()
            acks[n] = ack
            val msg = "$token $n $cmd"
            for (attempt in 0 until 6) {
                runCatching { rawSend(sock, msg) }
                if (withTimeoutOrNull(90L + attempt * 60L) { ack.await() } != null) break
            }
            acks.remove(n)
            onAck?.let { runCatching(it) }
        }
    }

    private suspend fun pingLoop() {
        while (scope.isActive && socket != null) {
            sendFast("ping ${SystemClock.elapsedRealtime()}")
            delay(1500)
            val silent = SystemClock.elapsedRealtime() - lastPong
            if (_state.value == ConnState.Connected && silent > 4500) {
                _state.value = ConnState.Reconnecting
                _latency.value = -1
            }
        }
    }

    private fun receiveLoop(sock: DatagramSocket) {
        val buf = ByteArray(2048)
        while (!sock.isClosed) {
            val packet = DatagramPacket(buf, buf.size)
            try {
                sock.receive(packet)
            } catch (e: Exception) {
                if (sock.isClosed) return
                // ICMP port unreachable etc. — PC app not running yet; keep listening.
                Thread.sleep(200)
                continue
            }
            val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
            when {
                text.startsWith("ack ") -> text.substring(4).trim().toIntOrNull()?.let { acks[it]?.complete(Unit) }
                text.startsWith("pong ") -> {
                    val sent = text.substring(5).trim().toLongOrNull()
                    val now = SystemClock.elapsedRealtime()
                    lastPong = now
                    if (sent != null) _latency.value = ((now - sent) / 1).toInt().coerceAtLeast(1)
                    if (_state.value == ConnState.Reconnecting) _state.value = ConnState.Connected
                }
                text.startsWith("mode ") -> {
                    padMissing.value = text.endsWith(" nopad")
                    gameMode.value = text.startsWith("mode gamepad")
                }
                text.startsWith("vol ") -> {
                    val p = text.split(" ")
                    val level = p.getOrNull(1)?.toIntOrNull() ?: -1
                    _volume.value = VolumeState(level, p.getOrNull(2) == "1")
                }
                text.startsWith("OK|") || text.startsWith("ERR|pin") || text.startsWith("ERR|blocked") ->
                    handshake?.complete(text)
                text == "ERR|auth" -> {
                    val hs = handshake
                    if (hs != null) hs.complete(text) else authLost.value = true
                }
            }
        }
    }
}
