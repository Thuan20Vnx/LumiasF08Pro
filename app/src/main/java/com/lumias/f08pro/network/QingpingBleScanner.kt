package com.lumias.f08pro.network

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

data class QingpingReading(
    val mac: String,
    val name: String,
    val tempC: Double? = null,
    val humidityPct: Double? = null,
    val batteryPct: Int? = null,
    val rssi: Int = 0,
    val isConnectedGatt: Boolean = false,
    val isEncryptedOnly: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
)

/**
 * Dual-mode BLE reader for Qingping Bluetooth Alarm Clock (CGD1) & compatible Qingping sensors:
 * 1. Passive BLE Advertisement parser (Service Data 0xFDCD Qingping & 0xFE95 MiBeacon) when advertising.
 * 2. Shared BLE GATT reader (Service 22210000-554a-4546-5542-46534450464d, Char 00000100) so it works
 *    EVEN WHILE the official Qingping+ app holds an active GATT connection to the clock!
 */
object QingpingBleScanner {

    val UUID_QINGPING: ParcelUuid = ParcelUuid(UUID.fromString("0000fdcd-0000-1000-8000-00805f9b34fb"))
    val UUID_MIBEACON: ParcelUuid = ParcelUuid(UUID.fromString("0000fe95-0000-1000-8000-00805f9b34fb"))

    private val UUID_QINGPING_SERVICE: UUID = UUID.fromString("22210000-554a-4546-5542-46534450464d")
    private val UUID_QINGPING_LIVE_CHAR: UUID = UUID.fromString("00000100-0000-1000-8000-00805f9b34fb")
    private val UUID_QINGPING_DATA_ALT: UUID = UUID.fromString("00000002-0000-1000-8000-00805f9b34fb")
    private val UUID_BATTERY_SERVICE: UUID = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
    private val UUID_BATTERY_CHAR: UUID = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")
    private val UUID_ENV_SERVICE: UUID = UUID.fromString("0000181a-0000-1000-8000-00805f9b34fb")
    private val UUID_ENV_TEMP: UUID = UUID.fromString("00002a6e-0000-1000-8000-00805f9b34fb")
    private val UUID_ENV_HUM: UUID = UUID.fromString("00002a6f-0000-1000-8000-00805f9b34fb")
    private val UUID_CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    fun hasBlePermissions(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun isBluetoothEnabled(context: Context): Boolean {
        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return bm?.adapter?.isEnabled == true
    }

    /**
     * Parses Qingping GATT live temperature/humidity notification payload (Char 00000100).
     * Verified live on Qingping Bluetooth Alarm Clock (CGD1):
     * - 5 bytes: [0x00, tLo, tHi, hLo, hHi] (int16 LE / 100.0 °C, uint16 LE / 100.0 % RH)
     *   Example: 00 D6 0B 9C 1D -> 3030/100 = 30.3°C, 7580/100 = 75.8%
     * - 6 bytes: [len/flag, 0x01, tLo, tHi, hLo, hHi] (int16 LE / 10.0 °C, uint16 LE / 10.0 % RH)
     * - 4 bytes: [tLo, tHi, hLo, hHi] (auto-scaled /100.0 or /10.0)
     */
    fun parseQingpingGattLivePayload(data: ByteArray): Pair<Double, Double>? {
        return when {
            data.size == 5 && (data[0].toInt() and 0xFF) == 0x00 -> {
                val tempRaw = (data[1].toInt() and 0xFF) or (data[2].toInt() shl 8)
                val humRaw = (data[3].toInt() and 0xFF) or ((data[4].toInt() and 0xFF) shl 8)
                val tempC = tempRaw / 100.0
                val humPct = humRaw / 100.0
                if (tempC in -30.0..80.0 && humPct in 0.0..100.0) tempC to humPct else null
            }
            data.size >= 6 && (data[1].toInt() and 0xFF) == 0x01 -> {
                val tempRaw = (data[2].toInt() and 0xFF) or (data[3].toInt() shl 8)
                val humRaw = (data[4].toInt() and 0xFF) or ((data[5].toInt() and 0xFF) shl 8)
                val divisor = if (tempRaw > 800 || humRaw > 1000) 100.0 else 10.0
                val tempC = tempRaw / divisor
                val humPct = humRaw / divisor
                if (tempC in -30.0..80.0 && humPct in 0.0..100.0) tempC to humPct else null
            }
            data.size == 4 -> {
                val tempRaw = (data[0].toInt() and 0xFF) or (data[1].toInt() shl 8)
                val humRaw = (data[2].toInt() and 0xFF) or ((data[3].toInt() and 0xFF) shl 8)
                val divisor = if (tempRaw > 800 || humRaw > 1000) 100.0 else 10.0
                val tempC = tempRaw / divisor
                val humPct = humRaw / divisor
                if (tempC in -30.0..80.0 && humPct in 0.0..100.0) tempC to humPct else null
            }
            else -> null
        }
    }

    /**
     * Pure-Kotlin parser for Qingping 0xFDCD service data bytes.
     */
    fun parseQingpingFdcd(mac: String, deviceName: String, data: ByteArray, rssi: Int = 0): QingpingReading? {
        if (data.size < 10) return null
        val productId = data[1].toInt() and 0xFF
        var tempC: Double? = null
        var humidity: Double? = null
        var battery: Int? = null

        var idx = 8
        while (idx + 2 <= data.size) {
            val type = data[idx].toInt() and 0xFF
            val len = data[idx + 1].toInt() and 0xFF
            if (idx + 2 + len > data.size) break
            when {
                type == 0x01 && len == 4 -> {
                    val tempRaw = (data[idx + 2].toInt() and 0xFF) or (data[idx + 3].toInt() shl 8)
                    val humRaw = (data[idx + 4].toInt() and 0xFF) or ((data[idx + 5].toInt() and 0xFF) shl 8)
                    tempC = tempRaw / 10.0
                    humidity = (humRaw / 10.0).coerceIn(0.0, 100.0)
                }
                type == 0x02 && len == 1 -> {
                    battery = (data[idx + 2].toInt() and 0xFF).coerceIn(0, 100)
                }
            }
            idx += 2 + len
        }

        val resolvedName = deviceName.ifBlank {
            when (productId) {
                0x0C -> "Qingping Alarm Clock (CGD1)"
                0x01, 0x07, 0x16 -> "Qingping Temp & RH (CGG1)"
                0x12 -> "Qingping Temp & RH Lite (CGDK2)"
                0x09 -> "Qingping Barometer (CGP1W)"
                else -> "Qingping Sensor (0x%02X)".format(productId)
            }
        }
        return QingpingReading(
            mac = mac.uppercase(),
            name = resolvedName,
            tempC = tempC,
            humidityPct = humidity,
            batteryPct = battery,
            rssi = rssi,
            isEncryptedOnly = false
        )
    }

    /**
     * Pure-Kotlin parser for Xiaomi MiBeacon 0xFE95 service data bytes (unencrypted frames).
     */
    fun parseMiBeaconFe95(mac: String, deviceName: String, data: ByteArray, rssi: Int = 0): QingpingReading? {
        if (data.size < 5) return null
        val frameCtrl = (data[0].toInt() and 0xFF) or ((data[1].toInt() and 0xFF) shl 8)
        val productId = (data[2].toInt() and 0xFF) or ((data[3].toInt() and 0xFF) shl 8)
        val isEncrypted = (frameCtrl and 0x0008) != 0
        val hasMac = (frameCtrl and 0x0010) != 0
        val hasCapability = (frameCtrl and 0x0020) != 0
        val hasObject = (frameCtrl and 0x0040) != 0

        val isKnownTempSensor = productId in setOf(0x0576, 0x0347, 0x0B48, 0x055B, 0x045B, 0x01AA, 0x098B)
        val resolvedName = deviceName.ifBlank {
            when (productId) {
                0x0576 -> "Qingping Alarm Clock (CGD1)"
                0x0347, 0x0B48 -> "Qingping Temp & RH (CGG1)"
                0x055B -> "Xiaomi Temp & RH 2"
                else -> "MiBeacon Sensor (0x%04X)".format(productId)
            }
        }

        if (isEncrypted) {
            return if (isKnownTempSensor || isQingpingName(deviceName)) {
                QingpingReading(
                    mac = mac.uppercase(),
                    name = resolvedName,
                    rssi = rssi,
                    isEncryptedOnly = true
                )
            } else null
        }
        if (!hasObject) return null

        var offset = 5
        if (hasMac) offset += 6
        if (hasCapability) {
            if (offset >= data.size) return null
            val cap = data[offset].toInt() and 0xFF
            offset += 1
            if ((cap and 0x20) != 0) offset += 1
        }

        var tempC: Double? = null
        var humidity: Double? = null
        var battery: Int? = null

        while (offset + 3 <= data.size) {
            val objId = (data[offset].toInt() and 0xFF) or ((data[offset + 1].toInt() and 0xFF) shl 8)
            val objLen = data[offset + 2].toInt() and 0xFF
            val valOff = offset + 3
            if (valOff + objLen > data.size) break
            when {
                objId == 0x100D && objLen == 4 -> {
                    val tempRaw = (data[valOff].toInt() and 0xFF) or (data[valOff + 1].toInt() shl 8)
                    val humRaw = (data[valOff + 2].toInt() and 0xFF) or ((data[valOff + 3].toInt() and 0xFF) shl 8)
                    tempC = tempRaw / 10.0
                    humidity = (humRaw / 10.0).coerceIn(0.0, 100.0)
                }
                objId == 0x1004 && objLen == 2 -> {
                    val tempRaw = (data[valOff].toInt() and 0xFF) or (data[valOff + 1].toInt() shl 8)
                    tempC = tempRaw / 10.0
                }
                objId == 0x1006 && objLen == 2 -> {
                    val humRaw = (data[valOff].toInt() and 0xFF) or ((data[valOff + 1].toInt() and 0xFF) shl 8)
                    humidity = (humRaw / 10.0).coerceIn(0.0, 100.0)
                }
                objId == 0x100A && objLen == 1 -> {
                    battery = (data[valOff].toInt() and 0xFF).coerceIn(0, 100)
                }
            }
            offset = valOff + objLen
        }

        if (tempC == null && humidity == null && battery == null) return null
        return QingpingReading(
            mac = mac.uppercase(),
            name = resolvedName,
            tempC = tempC,
            humidityPct = humidity,
            batteryPct = battery,
            rssi = rssi,
            isEncryptedOnly = false
        )
    }

    private fun isQingpingName(name: String?): Boolean {
        val n = name.orEmpty()
        return n.contains("Qingping", true) ||
            n.contains("ClearGrass", true) ||
            n.contains("CGD", true) ||
            n.contains("CGG", true) ||
            n.contains("Alarm Clock", true)
    }

    /**
     * Immediately lists already-connected BLE GATT devices and bonded Qingping devices
     * (crucial because Qingping+ app holds an active GATT connection, stopping BLE adverts!).
     */
    @SuppressLint("MissingPermission")
    fun getKnownQingpingDevices(context: Context): List<QingpingReading> {
        if (!hasBlePermissions(context) || !isBluetoothEnabled(context)) return emptyList()
        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager ?: return emptyList()
        val result = LinkedHashMap<String, QingpingReading>()

        // 1. Active GATT-connected devices
        runCatching { bm.getConnectedDevices(BluetoothProfile.GATT) }.getOrDefault(emptyList()).forEach { dev ->
            val name = runCatching { dev.name }.getOrNull().orEmpty()
            val mac = dev.address?.uppercase().orEmpty()
            if (mac.isNotBlank() && isQingpingName(name)) {
                result[mac] = QingpingReading(mac = mac, name = name, isConnectedGatt = true)
            }
        }
        // 2. Bonded devices
        runCatching { bm.adapter?.bondedDevices }.getOrNull().orEmpty().forEach { dev ->
            val name = runCatching { dev.name }.getOrNull().orEmpty()
            val mac = dev.address?.uppercase().orEmpty()
            if (mac.isNotBlank() && isQingpingName(name) && !result.containsKey(mac)) {
                result[mac] = QingpingReading(mac = mac, name = name, isConnectedGatt = false)
            }
        }
        return result.values.toList()
    }

    /**
     * Reads live Temperature, Humidity & Battery directly via shared Android BLE GATT connection.
     * Works even while the official Qingping+ app is connected!
     */
    @SuppressLint("MissingPermission")
    suspend fun readViaGatt(
        context: Context,
        mac: String,
        timeoutMs: Long = 9_000L,
        onLog: ((String) -> Unit)? = null
    ): QingpingReading? = withContext(Dispatchers.IO) {
        if (!hasBlePermissions(context) || !isBluetoothEnabled(context)) return@withContext null
        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager ?: return@withContext null
        val adapter = bm.adapter ?: return@withContext null
        val device = runCatching { adapter.getRemoteDevice(mac.uppercase()) }.getOrNull() ?: return@withContext null
        val deviceName = runCatching { device.name }.getOrNull().orEmpty().ifBlank { "Qingping Alarm Clock" }

        var tempC: Double? = null
        var humPct: Double? = null
        var battPct: Int? = null
        val done = AtomicBoolean(false)
        val pendingNotifyChars = ArrayDeque<BluetoothGattCharacteristic>()
        val pendingReadChars = ArrayDeque<BluetoothGattCharacteristic>()

        fun processValue(uuid: UUID, bytes: ByteArray) {
            when (uuid) {
                UUID_BATTERY_CHAR -> {
                    if (bytes.isNotEmpty()) battPct = (bytes[0].toInt() and 0xFF).coerceIn(0, 100)
                }
                UUID_ENV_TEMP -> {
                    if (bytes.size >= 2) {
                        val raw = (bytes[0].toInt() and 0xFF) or (bytes[1].toInt() shl 8)
                        tempC = raw / 100.0
                    }
                }
                UUID_ENV_HUM -> {
                    if (bytes.size >= 2) {
                        val raw = (bytes[0].toInt() and 0xFF) or ((bytes[1].toInt() and 0xFF) shl 8)
                        humPct = (raw / 100.0).coerceIn(0.0, 100.0)
                    }
                }
                else -> {
                    parseQingpingGattLivePayload(bytes)?.let { (t, h) ->
                        tempC = t
                        humPct = h
                        done.set(true)
                    }
                }
            }
        }

        fun drainQueue(gatt: BluetoothGatt) {
            val nextNotify = synchronized(pendingNotifyChars) { pendingNotifyChars.removeFirstOrNull() }
            if (nextNotify != null) {
                gatt.setCharacteristicNotification(nextNotify, true)
                val cccd = nextNotify.getDescriptor(UUID_CCCD)
                if (cccd != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                    } else {
                        @Suppress("DEPRECATION")
                        cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        @Suppress("DEPRECATION")
                        gatt.writeDescriptor(cccd)
                    }
                    return
                }
            }
            val nextRead = synchronized(pendingReadChars) { pendingReadChars.removeFirstOrNull() }
            if (nextRead != null) {
                gatt.readCharacteristic(nextRead)
            }
        }

        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    gatt.discoverServices()
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    done.set(true)
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    done.set(true)
                    return
                }

                // 1. Qingping service 22210000 -> subscribe to live data char 00000100 (and any notify char)
                gatt.getService(UUID_QINGPING_SERVICE)?.let { qpSvc ->
                    qpSvc.getCharacteristic(UUID_QINGPING_LIVE_CHAR)?.let { ch ->
                        synchronized(pendingNotifyChars) { pendingNotifyChars.addLast(ch) }
                        if ((ch.properties and BluetoothGattCharacteristic.PROPERTY_READ) != 0) {
                            synchronized(pendingReadChars) { pendingReadChars.addLast(ch) }
                        }
                    }
                    // Also subscribe to any other notify/indicate char inside Qingping service (except auth/data_alt if already added)
                    qpSvc.characteristics.forEach { ch ->
                        if (ch.uuid != UUID_QINGPING_LIVE_CHAR && ch.uuid != UUID_QINGPING_DATA_ALT) {
                            val props = ch.properties
                            if ((props and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) {
                                synchronized(pendingNotifyChars) { pendingNotifyChars.addLast(ch) }
                            }
                        }
                    }
                }

                // 2. Standard Environmental Sensing (0x181A) if exposed
                gatt.getService(UUID_ENV_SERVICE)?.let { envSvc ->
                    envSvc.getCharacteristic(UUID_ENV_TEMP)?.let { synchronized(pendingReadChars) { pendingReadChars.addLast(it) } }
                    envSvc.getCharacteristic(UUID_ENV_HUM)?.let { synchronized(pendingReadChars) { pendingReadChars.addLast(it) } }
                }

                // 3. Battery Service (0x180F)
                gatt.getService(UUID_BATTERY_SERVICE)?.getCharacteristic(UUID_BATTERY_CHAR)?.let {
                    synchronized(pendingReadChars) { pendingReadChars.addLast(it) }
                }

                drainQueue(gatt)
            }

            override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
                drainQueue(gatt)
            }

            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
                status: Int
            ) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    processValue(characteristic.uuid, value)
                }
                drainQueue(gatt)
            }

            @Deprecated("Deprecated in API 33")
            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && status == BluetoothGatt.GATT_SUCCESS) {
                    @Suppress("DEPRECATION")
                    characteristic.value?.let { processValue(characteristic.uuid, it) }
                }
                drainQueue(gatt)
            }

            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray
            ) {
                processValue(characteristic.uuid, value)
            }

            @Deprecated("Deprecated in API 33")
            override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    @Suppress("DEPRECATION")
                    characteristic.value?.let { processValue(characteristic.uuid, it) }
                }
            }
        }

        val gatt = runCatching {
            device.connectGatt(context.applicationContext, false, callback, BluetoothDevice.TRANSPORT_LE)
        }.getOrNull() ?: return@withContext null

        try {
            val deadline = System.currentTimeMillis() + timeoutMs
            while (System.currentTimeMillis() < deadline && !done.get()) {
                delay(200L)
            }
            // Wait a brief moment for battery read if temp arrived first
            if (tempC != null && battPct == null) delay(500L)
        } finally {
            runCatching { gatt.disconnect() }
            runCatching { gatt.close() }
        }

        if (tempC == null && humPct == null && battPct == null) return@withContext null
        QingpingReading(
            mac = mac.uppercase(),
            name = deviceName,
            tempC = tempC,
            humidityPct = humPct,
            batteryPct = battPct,
            isConnectedGatt = true
        )
    }

    /**
     * Persistent real-time BLE GATT notification stream for QingpingSyncMode.LIVE ("Luôn đọc").
     * Keeps subscribed to Char 00000100 and emits live Temp + Humidity updates whenever the clock
     * reports a change (or at most every ~2 seconds). Automatically closes GATT on coroutine cancel.
     */
    @SuppressLint("MissingPermission")
    fun observeLiveGatt(context: Context, mac: String): Flow<QingpingReading> = callbackFlow {
        if (!hasBlePermissions(context) || !isBluetoothEnabled(context)) {
            close()
            return@callbackFlow
        }
        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val device = runCatching { bm?.adapter?.getRemoteDevice(mac.uppercase()) }.getOrNull()
        if (device == null) {
            close()
            return@callbackFlow
        }
        val deviceName = runCatching { device.name }.getOrNull().orEmpty().ifBlank { "Qingping Alarm Clock" }
        var lastBatt: Int? = null
        var lastEmitMs = 0L
        var lastTemp: Double? = null
        var lastHum: Double? = null

        fun handleLiveBytes(uuid: UUID, bytes: ByteArray) {
            if (uuid == UUID_BATTERY_CHAR && bytes.isNotEmpty()) {
                lastBatt = (bytes[0].toInt() and 0xFF).coerceIn(0, 100)
                return
            }
            val parsed = parseQingpingGattLivePayload(bytes) ?: return
            val (t, h) = parsed
            val now = System.currentTimeMillis()
            val changed = lastTemp != t || lastHum != h
            if (changed || now - lastEmitMs >= 5_000L) {
                lastTemp = t
                lastHum = h
                lastEmitMs = now
                trySend(
                    QingpingReading(
                        mac = mac.uppercase(),
                        name = deviceName,
                        tempC = t,
                        humidityPct = h,
                        batteryPct = lastBatt,
                        isConnectedGatt = true,
                        updatedAtMs = now
                    )
                )
            }
        }

        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    gatt.discoverServices()
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    close()
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    close()
                    return
                }
                val liveChar = gatt.getService(UUID_QINGPING_SERVICE)?.getCharacteristic(UUID_QINGPING_LIVE_CHAR)
                if (liveChar != null) {
                    gatt.setCharacteristicNotification(liveChar, true)
                    val cccd = liveChar.getDescriptor(UUID_CCCD)
                    if (cccd != null) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                        } else {
                            @Suppress("DEPRECATION")
                            cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                            @Suppress("DEPRECATION")
                            gatt.writeDescriptor(cccd)
                        }
                    }
                }
            }

            override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
                // Read battery once after live notifications are enabled
                gatt.getService(UUID_BATTERY_SERVICE)?.getCharacteristic(UUID_BATTERY_CHAR)?.let {
                    gatt.readCharacteristic(it)
                }
            }

            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
                status: Int
            ) {
                if (status == BluetoothGatt.GATT_SUCCESS) handleLiveBytes(characteristic.uuid, value)
            }

            @Deprecated("Deprecated in API 33")
            override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && status == BluetoothGatt.GATT_SUCCESS) {
                    @Suppress("DEPRECATION")
                    characteristic.value?.let { handleLiveBytes(characteristic.uuid, it) }
                }
            }

            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray
            ) {
                handleLiveBytes(characteristic.uuid, value)
            }

            @Deprecated("Deprecated in API 33")
            override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    @Suppress("DEPRECATION")
                    characteristic.value?.let { handleLiveBytes(characteristic.uuid, it) }
                }
            }
        }

        val gatt = runCatching {
            device.connectGatt(context.applicationContext, false, callback, BluetoothDevice.TRANSPORT_LE)
        }.getOrNull()

        if (gatt == null) {
            close()
            return@callbackFlow
        }

        awaitClose {
            runCatching { gatt.disconnect() }
            runCatching { gatt.close() }
        }
    }

    /**
     * Scans nearby BLE advertisements AND includes already-bonded / GATT-connected Qingping devices!
     */
    @SuppressLint("MissingPermission")
    suspend fun scanSensors(
        context: Context,
        durationMs: Long = 6_500L,
        targetMac: String = "",
        onLiveUpdate: ((List<QingpingReading>) -> Unit)? = null
    ): List<QingpingReading> = withContext(Dispatchers.IO) {
        if (!hasBlePermissions(context) || !isBluetoothEnabled(context)) return@withContext emptyList()
        val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager ?: return@withContext emptyList()
        val adapter: BluetoothAdapter = bm.adapter ?: return@withContext emptyList()
        val scanner = adapter.bluetoothLeScanner

        val found = LinkedHashMap<String, QingpingReading>()
        // Seed immediately with already-connected / bonded Qingping clocks!
        getKnownQingpingDevices(context).forEach { known ->
            found[known.mac] = known
        }
        if (found.isNotEmpty()) {
            onLiveUpdate?.invoke(found.values.toList())
        }

        val targetNorm = targetMac.trim().uppercase()
        val gotTargetTemp = AtomicBoolean(false)

        if (scanner != null) {
            val callback = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult) {
                    val record = result.scanRecord ?: return
                    val mac = result.device?.address?.uppercase().orEmpty()
                    if (mac.isBlank()) return
                    val rawName = record.deviceName ?: runCatching { result.device?.name }.getOrNull().orEmpty()

                    val fdcd = record.getServiceData(UUID_QINGPING)
                    val fe95 = record.getServiceData(UUID_MIBEACON)

                    val parsed = when {
                        fdcd != null -> parseQingpingFdcd(mac, rawName, fdcd, result.rssi)
                        fe95 != null -> parseMiBeaconFe95(mac, rawName, fe95, result.rssi)
                        isQingpingName(rawName) -> QingpingReading(mac = mac, name = rawName, rssi = result.rssi)
                        else -> null
                    } ?: return

                    synchronized(found) {
                        val prev = found[mac]
                        val merged = if (prev != null) {
                            prev.copy(
                                name = if (parsed.name.isNotBlank() && !parsed.name.startsWith("MiBeacon")) parsed.name else prev.name,
                                tempC = parsed.tempC ?: prev.tempC,
                                humidityPct = parsed.humidityPct ?: prev.humidityPct,
                                batteryPct = parsed.batteryPct ?: prev.batteryPct,
                                rssi = parsed.rssi,
                                isEncryptedOnly = if (parsed.tempC != null || prev.tempC != null) false else parsed.isEncryptedOnly,
                                updatedAtMs = System.currentTimeMillis()
                            )
                        } else {
                            parsed
                        }
                        found[mac] = merged
                        if (targetNorm.isNotBlank() && mac == targetNorm && merged.tempC != null) {
                            gotTargetTemp.set(true)
                        }
                        onLiveUpdate?.invoke(found.values.sortedByDescending { it.tempC != null || it.isConnectedGatt })
                    }
                }
            }

            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_BALANCED)
                .build()

            if (runCatching { scanner.startScan(null, settings, callback) }.isSuccess) {
                try {
                    val deadline = System.currentTimeMillis() + durationMs
                    while (System.currentTimeMillis() < deadline && !gotTargetTemp.get()) {
                        delay(250L)
                    }
                } finally {
                    runCatching { scanner.stopScan(callback) }
                }
            }
        }

        // If any known connected Qingping clock didn't advertise (because Qingping+ holds GATT),
        // read its live Temp & Humidity right over shared GATT so the scan list shows real numbers!
        val gattTargets = synchronized(found) {
            found.values.filter { it.tempC == null && (targetNorm.isBlank() || it.mac == targetNorm) }.toList()
        }
        for (dev in gattTargets) {
            val live = readViaGatt(context, dev.mac, timeoutMs = 5_000L)
            if (live != null) {
                synchronized(found) {
                    val prev = found[dev.mac] ?: dev
                    found[dev.mac] = prev.copy(
                        tempC = live.tempC ?: prev.tempC,
                        humidityPct = live.humidityPct ?: prev.humidityPct,
                        batteryPct = live.batteryPct ?: prev.batteryPct,
                        isConnectedGatt = true,
                        updatedAtMs = System.currentTimeMillis()
                    )
                    onLiveUpdate?.invoke(found.values.sortedByDescending { it.tempC != null || it.isConnectedGatt })
                }
            }
        }

        synchronized(found) {
            found.values.sortedWith(
                compareByDescending<QingpingReading> { it.tempC != null }
                    .thenByDescending { it.isConnectedGatt }
                    .thenByDescending { it.rssi }
            )
        }
    }
}
