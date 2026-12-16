package com.lumias.f08pro.network

import com.lumias.f08pro.crypto.MiioCrypto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Lightweight UDP broadcast discovery to automatically re-locate the Lumias F08 Pro
 * by DID if the home Wi-Fi router reassigns a new local IP.
 */
object MiioLanDiscovery {
    private const val PORT = 54321

    suspend fun findDeviceIpByDid(targetDid: String, timeoutMs: Long = 2800L): String? =
        withContext(Dispatchers.IO) {
            val targetDidLong = targetDid.toLongOrNull() ?: return@withContext null
            try {
                DatagramSocket().use { socket ->
                    socket.broadcast = true
                    socket.soTimeout = 900
                    val bcast = InetAddress.getByName("255.255.255.255")
                    socket.send(DatagramPacket(MiioCrypto.HELLO_PACKET, MiioCrypto.HELLO_PACKET.size, bcast, PORT))

                    val deadline = System.currentTimeMillis() + timeoutMs
                    val buf = ByteArray(1024)
                    while (System.currentTimeMillis() < deadline) {
                        val pkt = DatagramPacket(buf, buf.size)
                        try {
                            socket.receive(pkt)
                            val raw = pkt.data.copyOf(pkt.length)
                            if (raw.size >= 32) {
                                val parsed = MiioCrypto.parseMiioPacket(raw, null)
                                val did = ByteBuffer.wrap(parsed.deviceIdBytes)
                                    .order(ByteOrder.BIG_ENDIAN).int.toLong() and 0xFFFFFFFFL
                                if (did == targetDidLong) {
                                    return@withContext pkt.address.hostAddress
                                }
                            }
                        } catch (_: SocketTimeoutException) {
                            // Try one more broadcast if time remains
                            if (System.currentTimeMillis() + 600L < deadline) {
                                socket.send(
                                    DatagramPacket(MiioCrypto.HELLO_PACKET, MiioCrypto.HELLO_PACKET.size, bcast, PORT)
                                )
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // Ignore if Wi-Fi is off
            }
            null
        }
}
