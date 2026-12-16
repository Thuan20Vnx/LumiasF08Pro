package com.lumias.f08pro.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.lumias.f08pro.crypto.MiioCrypto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class FanApProbe(
    val gatewayIp: String,
    val did: String,
    val deviceIdBytes: ByteArray,
    val stamp: Int,
    val tokenHex: String
)

/**
 * Full Mi Home-compatible Wi-Fi device provisioner:
 * Probes the fan in AP mode (e.g. 192.168.99.1:54321) and sends `miIO.config_router`
 * with the user's real Mi UID + Xiaomi Cloud `bind_key` so the fan joins home Wi-Fi
 * and binds directly to the user's Mi account without installing Mi Home.
 */
object MiHomeProvisioner {
    private const val PORT = 54321

    @Suppress("DEPRECATION")
    private fun findWifiNetwork(context: Context): Network? {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return cm.allNetworks.firstOrNull { net ->
            val caps = cm.getNetworkCapabilities(net)
            caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        }
    }

    private fun detectWifiGatewayIp(context: Context, wifiNet: Network?): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        if (wifiNet != null) {
            val lp = cm.getLinkProperties(wifiNet)
            val gw = lp?.routes
                ?.mapNotNull { it.gateway as? Inet4Address }
                ?.firstOrNull { !it.isAnyLocalAddress && !it.isLoopbackAddress }
                ?.hostAddress
            if (!gw.isNullOrBlank()) return gw
        }
        return "192.168.99.1"
    }

    suspend fun probeApFan(context: Context): FanApProbe = withContext(Dispatchers.IO) {
        val wifiNet = findWifiNetwork(context)
        val candidates = linkedSetOf(
            detectWifiGatewayIp(context, wifiNet),
            "192.168.99.1",
            "192.168.5.1",
            "192.168.4.1"
        )

        var lastErr: Exception? = null
        for (ip in candidates) {
            try {
                DatagramSocket().use { socket ->
                    wifiNet?.bindSocket(socket)
                    socket.soTimeout = 1500
                    val addr = InetAddress.getByName(ip)
                    socket.send(DatagramPacket(MiioCrypto.HELLO_PACKET, MiioCrypto.HELLO_PACKET.size, addr, PORT))

                    val buf = ByteArray(1024)
                    val resp = DatagramPacket(buf, buf.size)
                    socket.receive(resp)

                    val raw = resp.data.copyOf(resp.length)
                    require(raw.size >= 32) { "Gói HELLO quá ngắn" }
                    val parsed = MiioCrypto.parseMiioPacket(raw, null)
                    val tokenHex = MiioCrypto.bytesToHex(raw.copyOfRange(16, 32)).lowercase()
                    require(tokenHex != "ffffffffffffffffffffffffffffffff" && tokenHex != "00000000000000000000000000000000") {
                        "Quạt chưa ở chế độ AP ghép nối (Token bị khóa)"
                    }
                    val didUnsigned = ByteBuffer.wrap(parsed.deviceIdBytes)
                        .order(ByteOrder.BIG_ENDIAN).int.toLong() and 0xFFFFFFFFL

                    return@withContext FanApProbe(
                        gatewayIp = ip,
                        did = didUnsigned.toString(),
                        deviceIdBytes = parsed.deviceIdBytes,
                        stamp = parsed.stamp,
                        tokenHex = tokenHex
                    )
                }
            } catch (e: Exception) {
                lastErr = e
            }
        }
        throw IllegalStateException(
            "Không tìm thấy quạt ở chế độ AP (${lastErr?.message ?: "timeout"}). " +
                "Hãy kết nối điện thoại vào Wi-Fi do quạt phát ra (nwt-fan-zlhw_miap…)."
        )
    }

    suspend fun sendConfigRouter(
        context: Context,
        probe: FanApProbe,
        homeSsid: String,
        homePassword: String,
        miUid: Long,
        bindKey: String,
        server: String
    ): String = withContext(Dispatchers.IO) {
        val wifiNet = findWifiNetwork(context)
        val tokenBytes = MiioCrypto.hexToBytes(probe.tokenHex)
        val params = JSONObject().apply {
            put("ssid", homeSsid)
            put("passwd", homePassword)
            put("uid", miUid)
            put("bind_key", bindKey)
            put("country_domain", if (server == "cn") "cn" else "sg")
            put("tz", "Asia/Ho_Chi_Minh")
            put("gmt_offset", 25200)
        }
        val payload = JSONObject().apply {
            put("id", 1)
            put("method", "miIO.config_router")
            put("params", params)
        }.toString()

        DatagramSocket().use { socket ->
            wifiNet?.bindSocket(socket)
            socket.soTimeout = 3000
            val addr = InetAddress.getByName(probe.gatewayIp)
            val pkt = MiioCrypto.buildMiioPacket(
                deviceIdBytes = probe.deviceIdBytes,
                stamp = probe.stamp + 1,
                tokenBytes = tokenBytes,
                jsonPayload = payload
            )
            socket.send(DatagramPacket(pkt, pkt.size, addr, PORT))

            val buf = ByteArray(2048)
            val resp = DatagramPacket(buf, buf.size)
            socket.receive(resp)
            val parsed = MiioCrypto.parseMiioPacket(resp.data.copyOf(resp.length), tokenBytes)
            parsed.payloadJson.ifBlank { "OK" }
        }
    }
}
