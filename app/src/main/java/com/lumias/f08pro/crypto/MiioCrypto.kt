package com.lumias.f08pro.crypto

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

data class MiioPacket(
    val deviceIdBytes: ByteArray,
    val stamp: Int,
    val payloadJson: String
)

/**
 * Pure JVM/Android cryptography for Xiaomi miIO LAN (UDP 54321, AES-128-CBC)
 * and Xiaomi Cloud RC4-drop1024 API encryption.
 */
object MiioCrypto {

    val HELLO_PACKET: ByteArray = hexToBytes(
        "21310020ffffffffffffffffffffffffffffffffffffffffffffffffffffffff"
    )

    fun hexToBytes(hex: String): ByteArray {
        val clean = hex.replace(":", "").replace("-", "").replace(" ", "").trim()
        require(clean.length % 2 == 0) { "Chuỗi hex không hợp lệ (độ dài lẻ)" }
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    fun bytesToHex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02x".format(it.toInt() and 0xFF) }

    fun md5(vararg chunks: ByteArray): ByteArray {
        val md = MessageDigest.getInstance("MD5")
        for (chunk in chunks) {
            md.update(chunk)
        }
        return md.digest()
    }

    fun miioKey(tokenBytes: ByteArray): ByteArray = md5(tokenBytes)

    fun miioIv(tokenBytes: ByteArray): ByteArray = md5(miioKey(tokenBytes), tokenBytes)

    fun encryptMiioPayload(tokenBytes: ByteArray, plaintext: ByteArray): ByteArray {
        val key = miioKey(tokenBytes)
        val iv = miioIv(tokenBytes)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        return cipher.doFinal(plaintext)
    }

    fun decryptMiioPayload(tokenBytes: ByteArray, ciphertext: ByteArray): ByteArray {
        val key = miioKey(tokenBytes)
        val iv = miioIv(tokenBytes)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        return cipher.doFinal(ciphertext)
    }

    fun buildMiioPacket(
        deviceIdBytes: ByteArray,
        stamp: Int,
        tokenBytes: ByteArray,
        jsonPayload: String
    ): ByteArray {
        require(deviceIdBytes.size == 4) { "deviceId phải gồm 4 byte" }
        require(tokenBytes.size == 16) { "miIO token phải gồm 16 byte (32 ký tự hex)" }

        val encrypted = encryptMiioPayload(
            tokenBytes,
            jsonPayload.toByteArray(StandardCharsets.UTF_8)
        )
        val totalLength = 32 + encrypted.size

        val header = ByteBuffer.allocate(32).order(ByteOrder.BIG_ENDIAN).apply {
            putShort(0x2131)
            putShort(totalLength.toShort())
            putInt(0)
            put(deviceIdBytes)
            putInt(stamp)
            put(tokenBytes)
        }.array()

        val checksum = md5(header, encrypted)
        System.arraycopy(checksum, 0, header, 16, 16)

        return header + encrypted
    }

    fun parseMiioPacket(packetBytes: ByteArray, tokenBytes: ByteArray?): MiioPacket {
        require(packetBytes.size >= 32) { "Gói tin miIO quá ngắn (${packetBytes.size} byte)" }
        val buf = ByteBuffer.wrap(packetBytes).order(ByteOrder.BIG_ENDIAN)
        val magic = buf.short.toInt() and 0xFFFF
        require(magic == 0x2131) { "Magic miIO không hợp lệ: 0x%04x".format(magic) }
        val length = buf.short.toInt() and 0xFFFF
        require(length in 32..packetBytes.size) { "Độ dài gói miIO không hợp lệ: $length" }
        buf.int // unknown1
        val deviceId = ByteArray(4)
        buf.get(deviceId)
        val stamp = buf.int

        if (length == 32 || tokenBytes == null) {
            return MiioPacket(deviceId, stamp, "")
        }

        val encrypted = packetBytes.copyOfRange(32, length)
        val decrypted = decryptMiioPayload(tokenBytes, encrypted)
        val cleanJson = String(decrypted, StandardCharsets.UTF_8).trimEnd('\u0000').trim()
        return MiioPacket(deviceId, stamp, cleanJson)
    }

    /**
     * RC4-drop1024 used by Xiaomi Cloud MIoT encrypted API.
     */
    fun rc4Drop1024(key: ByteArray, data: ByteArray): ByteArray {
        val s = IntArray(256) { it }
        var j = 0
        for (i in 0 until 256) {
            j = (j + s[i] + (key[i % key.size].toInt() and 0xFF)) and 0xFF
            val tmp = s[i]
            s[i] = s[j]
            s[j] = tmp
        }
        var i = 0
        j = 0
        repeat(1024) {
            i = (i + 1) and 0xFF
            j = (j + s[i]) and 0xFF
            val tmp = s[i]
            s[i] = s[j]
            s[j] = tmp
        }
        val out = ByteArray(data.size)
        for (k in data.indices) {
            i = (i + 1) and 0xFF
            j = (j + s[i]) and 0xFF
            val tmp = s[i]
            s[i] = s[j]
            s[j] = tmp
            val rnd = s[(s[i] + s[j]) and 0xFF]
            out[k] = (data[k].toInt() xor rnd).toByte()
        }
        return out
    }
}
