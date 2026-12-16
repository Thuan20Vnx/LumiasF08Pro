package com.lumias.f08pro

import com.lumias.f08pro.network.QingpingBleScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class QingpingBleParserTest {

    @Test
    fun parseQingpingFdcd_cgd1AlarmClock_returnsExactTempHumBattery() {
        // Real Qingping CGD1 0xFDCD service data format:
        // 08 0C [6-byte MAC] 01 04 [0x09 0x01 = 265 => 26.5C] [0x6E 0x02 = 622 => 62.2%] 02 01 [0x5A = 90%]
        val packet = byteArrayOf(
            0x08, 0x0C,
            0x11, 0x22, 0x33, 0x44, 0x55, 0x66,
            0x01, 0x04, 0x09, 0x01, 0x6E, 0x02,
            0x02, 0x01, 0x5A
        )
        val parsed = QingpingBleScanner.parseQingpingFdcd("66:55:44:33:22:11", "", packet, -58)
        assertNotNull(parsed)
        assertEquals("Qingping Alarm Clock (CGD1)", parsed!!.name)
        assertEquals(26.5, parsed.tempC!!, 0.001)
        assertEquals(62.2, parsed.humidityPct!!, 0.001)
        assertEquals(90, parsed.batteryPct)
    }

    @Test
    fun parseMiBeaconFe95_unencryptedTempHum_returnsValues() {
        // frameCtrl=0x50 0x00 (hasMac=0x10, hasObject=0x40, unencrypted)
        // productId=0x76 0x05 (0x0576 CGD1), frameCnt=0x01, mac=6 bytes
        // objId=0x0D 0x10 (0x100D), len=0x04, temp=284 (0x1C 0x01), hum=550 (0x26 0x02)
        val packet = byteArrayOf(
            0x50, 0x00,
            0x76, 0x05,
            0x01,
            0x11, 0x22, 0x33, 0x44, 0x55, 0x66,
            0x0D, 0x10, 0x04, 0x1C, 0x01, 0x26, 0x02
        )
        val parsed = QingpingBleScanner.parseMiBeaconFe95("AA:BB:CC:DD:EE:FF", "", packet, -62)
        assertNotNull(parsed)
        assertEquals(28.4, parsed!!.tempC!!, 0.001)
        assertEquals(55.0, parsed.humidityPct!!, 0.001)
    }

    @Test
    fun parseQingpingGattLivePayload_5ByteRealClockPacket_returnsExactTempAndHum() {
        // Real packet captured live from Qingping Alarm Clock (00000100): 00 D6 0B 9C 1D => 30.30C, 75.80%
        val live5 = byteArrayOf(0x00, 0xD6.toByte(), 0x0B, 0x9C.toByte(), 0x1D)
        val parsed = QingpingBleScanner.parseQingpingGattLivePayload(live5)
        assertNotNull(parsed)
        assertEquals(30.30, parsed!!.first, 0.001)
        assertEquals(75.80, parsed.second, 0.001)
    }

    @Test
    fun parseQingpingGattLivePayload_6ByteNotification_returnsTempAndHum() {
        // 05 01 09 01 6E 02 => 26.5C, 62.2%
        val live = byteArrayOf(0x05, 0x01, 0x09, 0x01, 0x6E, 0x02)
        val parsed = QingpingBleScanner.parseQingpingGattLivePayload(live)
        assertNotNull(parsed)
        assertEquals(26.5, parsed!!.first, 0.001)
        assertEquals(62.2, parsed.second, 0.001)
    }
}
