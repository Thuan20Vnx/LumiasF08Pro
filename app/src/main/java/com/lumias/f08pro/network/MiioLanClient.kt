package com.lumias.f08pro.network

import com.lumias.f08pro.crypto.MiioCrypto
import com.lumias.f08pro.protocol.LumiasProtocol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicInteger

/**
 * Low-latency local Wi-Fi miIO UDP client (port 54321).
 * - Keeps handshake cached for 5 minutes (stamp stays synced on every reply).
 * - Uses 550ms per-attempt timeout with 1 automatic fast retry so occasional Wi-Fi UDP drops
 *   recover instantly without missed taps.
 */
class MiioLanClient {

    private val msgId = AtomicInteger(100)
    private var cachedIp: String = ""
    private var cachedAddress: InetAddress? = null
    private var cachedTokenHex: String = ""
    private var cachedTokenBytes: ByteArray? = null
    private var cachedDeviceId: ByteArray? = null
    private var cachedStampOffsetSec: Long = 0L
    private var lastHandshakeMs: Long = 0L

    fun invalidateHandshake() {
        cachedDeviceId = null
        lastHandshakeMs = 0L
    }

    suspend fun getProperties(ip: String, tokenHex: String, did: String): JSONArray =
        withContext(Dispatchers.IO) {
            val resp = sendCommandWithRetry(
                ip = ip,
                tokenHex = tokenHex,
                method = "get_properties",
                params = LumiasProtocol.buildGetPropertiesParams(did),
                maxAttempts = 1
            )
            resp.optJSONArray("result") ?: error("LAN không trả về mảng result")
        }

    suspend fun setProperty(
        ip: String,
        tokenHex: String,
        did: String,
        siid: Int,
        piid: Int,
        value: Any
    ): Boolean = setProperties(
        ip = ip,
        tokenHex = tokenHex,
        params = LumiasProtocol.buildSetPropertyParams(did, siid, piid, value)
    )

    suspend fun setProperties(
        ip: String,
        tokenHex: String,
        params: JSONArray
    ): Boolean = withContext(Dispatchers.IO) {
        val resp = sendCommandWithRetry(
            ip = ip,
            tokenHex = tokenHex,
            method = "set_properties",
            params = params,
            maxAttempts = 1,
            timeoutMs = 1500
        )
        val arr = resp.optJSONArray("result") ?: return@withContext false
        if (arr.length() == 0) return@withContext false
        for (i in 0 until arr.length()) {
            if (arr.optJSONObject(i)?.optInt("code", -1) != 0) return@withContext false
        }
        true
    }

    private fun sendCommandWithRetry(
        ip: String,
        tokenHex: String,
        method: String,
        params: JSONArray,
        maxAttempts: Int,
        timeoutMs: Int = 1200
    ): JSONObject {
        var lastError: Exception? = null
        for (attempt in 1..maxAttempts) {
            try {
                return sendCommandOnce(ip, tokenHex, method, params, timeoutMs = timeoutMs)
            } catch (e: SocketTimeoutException) {
                lastError = e
                if (attempt < maxAttempts) {
                    invalidateHandshake()
                }
            } catch (e: Exception) {
                lastError = e
                invalidateHandshake()
                if (attempt == maxAttempts) throw e
            }
        }
        throw lastError ?: IllegalStateException("LAN timeout")
    }

    private fun sendCommandOnce(
        ip: String,
        tokenHex: String,
        method: String,
        params: JSONArray,
        timeoutMs: Int
    ): JSONObject {
        val tokenBytes = if (cachedTokenHex == tokenHex && cachedTokenBytes != null) {
            cachedTokenBytes!!
        } else {
            MiioCrypto.hexToBytes(tokenHex).also {
                cachedTokenHex = tokenHex
                cachedTokenBytes = it
            }
        }
        val address = if (cachedIp == ip && cachedAddress != null) {
            cachedAddress!!
        } else {
            InetAddress.getByName(ip).also {
                cachedIp = ip
                cachedAddress = it
            }
        }

        DatagramSocket().use { socket ->
            socket.soTimeout = timeoutMs

            val nowMs = System.currentTimeMillis()
            if (cachedDeviceId == null || cachedIp != ip || nowMs - lastHandshakeMs > HANDSHAKE_TTL_MS) {
                val helloOut = DatagramPacket(MiioCrypto.HELLO_PACKET, MiioCrypto.HELLO_PACKET.size, address, PORT)
                socket.send(helloOut)

                val helloBuf = ByteArray(1024)
                val helloIn = DatagramPacket(helloBuf, helloBuf.size)
                socket.receive(helloIn)

                val parsedHello = MiioCrypto.parseMiioPacket(
                    helloIn.data.copyOf(helloIn.length),
                    null
                )
                cachedIp = ip
                cachedDeviceId = parsedHello.deviceIdBytes
                cachedStampOffsetSec = parsedHello.stamp.toLong() - (System.currentTimeMillis() / 1000L)
                lastHandshakeMs = System.currentTimeMillis()
            }

            val devId = cachedDeviceId ?: error("Handshake LAN thất bại")
            val stamp = ((System.currentTimeMillis() / 1000L) + cachedStampOffsetSec).toInt()
            val id = msgId.incrementAndGet()
            val payload = JSONObject().apply {
                put("id", id)
                put("method", method)
                put("params", params)
            }.toString()

            val packetBytes = MiioCrypto.buildMiioPacket(devId, stamp, tokenBytes, payload)
            val reqPacket = DatagramPacket(packetBytes, packetBytes.size, address, PORT)
            socket.send(reqPacket)

            val respBuf = ByteArray(4096)
            val respPacket = DatagramPacket(respBuf, respBuf.size)
            socket.receive(respPacket)

            val parsed = MiioCrypto.parseMiioPacket(
                respPacket.data.copyOf(respPacket.length),
                tokenBytes
            )
            cachedStampOffsetSec = parsed.stamp.toLong() - (System.currentTimeMillis() / 1000L)
            lastHandshakeMs = System.currentTimeMillis()

            if (parsed.payloadJson.isBlank()) {
                error("Gói trả về LAN rỗng")
            }
            val json = JSONObject(parsed.payloadJson)
            if (json.has("error")) {
                error("miIO lỗi: ${json.optJSONObject("error")?.optString("message") ?: json.optString("error")}")
            }
            return json
        }
    }

    companion object {
        const val PORT = 54321
        private const val HANDSHAKE_TTL_MS = 300_000L
    }
}
