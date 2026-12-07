package ru.astra.remote.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException

data class FoundPc(val name: String, val host: String, val port: Int)

object Discovery {
    const val PORT = 39501

    private fun broadcastAddresses(): List<InetAddress> {
        val out = mutableListOf<InetAddress>()
        runCatching {
            for (nif in java.util.Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nif.isUp || nif.isLoopback) continue
                for (ia in nif.interfaceAddresses) {
                    ia.broadcast?.let { out += it }
                }
            }
        }
        runCatching { out += InetAddress.getByName("255.255.255.255") }
        return out.distinct()
    }

    /** Broadcasts "ASTRA?" a few times and collects answers for [timeoutMs]. */
    suspend fun scan(timeoutMs: Long = 1600): List<FoundPc> = withContext(Dispatchers.IO) {
        val found = linkedMapOf<String, FoundPc>()
        val socket = try {
            DatagramSocket().apply { broadcast = true; soTimeout = 150 }
        } catch (e: Exception) {
            return@withContext emptyList()
        }
        socket.use { sock ->
            val probe = "ASTRA?".toByteArray()
            val targets = broadcastAddresses()
            val start = System.currentTimeMillis()
            var nextProbe = 0L
            val buf = ByteArray(512)
            while (System.currentTimeMillis() - start < timeoutMs) {
                val elapsed = System.currentTimeMillis() - start
                if (elapsed >= nextProbe) {
                    for (t in targets) runCatching { sock.send(DatagramPacket(probe, probe.size, t, PORT)) }
                    nextProbe += 450
                }
                try {
                    val packet = DatagramPacket(buf, buf.size)
                    sock.receive(packet)
                    val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    if (text.startsWith("ASTRA!|")) {
                        val p = text.split("|")
                        val host = packet.address.hostAddress ?: continue
                        found[host] = FoundPc(
                            name = p.getOrElse(1) { host },
                            host = host,
                            port = p.getOrNull(2)?.toIntOrNull() ?: 39500,
                        )
                    }
                } catch (_: SocketTimeoutException) {
                } catch (_: Exception) {
                }
            }
        }
        found.values.toList()
    }
}
