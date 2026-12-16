package com.lumias.f08pro

import com.lumias.f08pro.crypto.MiioCrypto
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.charset.StandardCharsets

class MiioCryptoTest {

    @Test
    fun miioPacketRoundTrip() {
        val token = MiioCrypto.hexToBytes("0123456789abcdef0123456789abcdef")
        val devId = byteArrayOf(0x11, 0x22, 0x33, 0x44)
        val stamp = 123456
        val json = """{"id":1,"method":"get_properties","params":[{"did":"123","siid":2,"piid":1}]}"""

        val packet = MiioCrypto.buildMiioPacket(devId, stamp, token, json)
        val parsed = MiioCrypto.parseMiioPacket(packet, token)

        assertArrayEquals(devId, parsed.deviceIdBytes)
        assertEquals(stamp, parsed.stamp)
        assertEquals(json, parsed.payloadJson)
    }

    @Test
    fun rc4Drop1024IsSymmetric() {
        val key = "secret-key-123".toByteArray(StandardCharsets.UTF_8)
        val plain = "Lumias F08 Pro nwt.fan.zlhw".toByteArray(StandardCharsets.UTF_8)
        val enc = MiioCrypto.rc4Drop1024(key, plain)
        val dec = MiioCrypto.rc4Drop1024(key, enc)
        assertArrayEquals(plain, dec)
    }
}
