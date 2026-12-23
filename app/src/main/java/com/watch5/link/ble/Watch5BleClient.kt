package com.watch5.link.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.util.Log
import com.watch5.link.protocol.ConnectionState
import com.watch5.link.protocol.PacketDirection
import com.watch5.link.protocol.PacketLogEntry
import com.watch5.link.protocol.ScannedWatch
import com.watch5.link.protocol.Watch5Uuids
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue

@SuppressLint("MissingPermission")
class Watch5BleClient(
    private val context: Context,
    private val onStateChanged: (ConnectionState, String?) -> Unit,
    private val onDeviceFound: (ScannedWatch) -> Unit,
    private val onPacketReceived: (UUID, ByteArray) -> Unit,
    private val onPacketLogged: (PacketLogEntry) -> Unit,
    private val onBatteryRead: (Int) -> Unit
) {
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager.adapter

    private var gatt: BluetoothGatt? = null
    private var normalWriteChar: BluetoothGattCharacteristic? = null
    private var healthWriteChar: BluetoothGattCharacteristic? = null
    private val pendingNotifyQueue = ConcurrentLinkedQueue<BluetoothGattCharacteristic>()
    private val writeQueue = ConcurrentLinkedQueue<Pair<UUID, ByteArray>>()
    private var isWriting = false
    @Volatile
    var negotiatedMtu: Int = 23
        private set

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val name = result.scanRecord?.deviceName ?: device.name ?: return
            val hasVeryFitService = result.scanRecord?.serviceUuids?.any {
                it.uuid == Watch5Uuids.SERVICE_VERYFIT
            } == true
            val looksLikeWatch = name.contains("realme", ignoreCase = true) ||
                name.contains("watch", ignoreCase = true) ||
                name.contains("rmw", ignoreCase = true) ||
                hasVeryFitService
            if (looksLikeWatch) {
                onDeviceFound(ScannedWatch(name = name, address = device.address, rssi = result.rssi))
            }
        }

        override fun onScanFailed(errorCode: Int) {
            onStateChanged(ConnectionState.ERROR, "BLE scan failed (code $errorCode)")
        }
    }

    fun isBluetoothEnabled(): Boolean = adapter?.isEnabled == true

    fun getKnownSystemDevices(): List<ScannedWatch> {
        val seen = LinkedHashMap<String, ScannedWatch>()
        runCatching {
            bluetoothManager.getConnectedDevices(BluetoothProfile.GATT).forEach { dev ->
                val name = dev.name ?: "Connected BLE Device"
                seen[dev.address] = ScannedWatch(name = "$name (OS GATT)", address = dev.address, rssi = 0)
            }
        }
        runCatching {
            adapter?.bondedDevices?.forEach { dev ->
                if (!seen.containsKey(dev.address)) {
                    val name = dev.name ?: "Paired Device"
                    seen[dev.address] = ScannedWatch(name = "$name (Paired)", address = dev.address, rssi = 0)
                }
            }
        }
        return seen.values.sortedByDescending {
            it.name.contains("realme", ignoreCase = true) || it.name.contains("watch", ignoreCase = true)
        }
    }

    fun startScan() {
        val scanner = adapter?.bluetoothLeScanner
        if (scanner == null || !isBluetoothEnabled()) {
            onStateChanged(ConnectionState.ERROR, "Bluetooth is off or unavailable")
            return
        }
        onStateChanged(ConnectionState.SCANNING, null)
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        scanner.startScan(null, settings, scanCallback)
    }

    fun stopScan() {
        adapter?.bluetoothLeScanner?.stopScan(scanCallback)
        if (gatt == null) {
            onStateChanged(ConnectionState.DISCONNECTED, null)
        }
    }

    fun connect(address: String) {
        stopScan()
        val device = adapter?.getRemoteDevice(address)
        if (device == null) {
            onStateChanged(ConnectionState.ERROR, "Device $address not found")
            return
        }
        gatt?.close()
        onStateChanged(ConnectionState.CONNECTING, null)
        gatt = device.connectGatt(context, false, gattCallback, android.bluetooth.BluetoothDevice.TRANSPORT_LE)
    }

    fun disconnect() {
        writeQueue.clear()
        pendingNotifyQueue.clear()
        isWriting = false
        gatt?.disconnect()
        gatt?.close()
        gatt = null
        normalWriteChar = null
        healthWriteChar = null
        onStateChanged(ConnectionState.DISCONNECTED, null)
    }

    fun enqueueWrite(charUuid: UUID, data: ByteArray, note: String = "") {
        writeQueue.add(charUuid to data)
        val channel = if (charUuid == Watch5Uuids.CHAR_HEALTH_WRITE) "0x0AF1" else "0x0AF6"
        val entry = PacketLogEntry(System.currentTimeMillis(), PacketDirection.TX, channel, data, note)
        Log.d("Watch5BLE", "TX $channel $note: ${entry.hexString}")
        onPacketLogged(entry)
        drainWriteQueue()
    }

    private fun drainWriteQueue() {
        if (isWriting) return
        val activeGatt = gatt ?: return
        val next = writeQueue.poll() ?: return
        val characteristic = when (next.first) {
            Watch5Uuids.CHAR_HEALTH_WRITE -> healthWriteChar ?: normalWriteChar
            else -> normalWriteChar
        } ?: return

        isWriting = true
        val props = characteristic.properties
        val writeType = if (next.first == Watch5Uuids.CHAR_HEALTH_WRITE &&
            (props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
        ) {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        } else if ((props and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0) {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        } else {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        }
        val started = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activeGatt.writeCharacteristic(characteristic, next.second, writeType) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            characteristic.writeType = writeType
            @Suppress("DEPRECATION")
            characteristic.value = next.second
            @Suppress("DEPRECATION")
            activeGatt.writeCharacteristic(characteristic)
        }
        if (!started) {
            Log.w("Watch5BLE", "writeCharacteristic failed immediately for ${characteristic.uuid} (props=$props)")
            isWriting = false
            drainWriteQueue()
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_DISCONNECTED) {
                onStateChanged(ConnectionState.ERROR, "GATT disconnected (status $status)")
                return
            }
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    onStateChanged(ConnectionState.DISCOVERING, null)
                    gatt.requestMtu(247)
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    onStateChanged(ConnectionState.DISCONNECTED, null)
                }
            }
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS && mtu >= 23) {
                negotiatedMtu = mtu
                Log.d("Watch5BLE", "Negotiated MTU: $mtu")
            }
            gatt.discoverServices()
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                onStateChanged(ConnectionState.ERROR, "Service discovery failed ($status)")
                return
            }
            val veryFitService = gatt.getService(Watch5Uuids.SERVICE_VERYFIT)
            if (veryFitService == null) {
                onStateChanged(ConnectionState.ERROR, "VeryFit 0x0AF0 service not found on device")
                return
            }
            normalWriteChar = veryFitService.getCharacteristic(Watch5Uuids.CHAR_NORMAL_WRITE)
            healthWriteChar = veryFitService.getCharacteristic(Watch5Uuids.CHAR_HEALTH_WRITE)
            Log.d(
                "Watch5BLE",
                "Discovered 0x0AF0: AF6 props=${normalWriteChar?.properties}, AF1 props=${healthWriteChar?.properties}"
            )

            pendingNotifyQueue.clear()
            veryFitService.getCharacteristic(Watch5Uuids.CHAR_NORMAL_NOTIFY)?.let { pendingNotifyQueue.add(it) }
            veryFitService.getCharacteristic(Watch5Uuids.CHAR_HEALTH_NOTIFY)?.let { pendingNotifyQueue.add(it) }
            enableNextNotification(gatt)
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            if (!enableNextNotification(gatt)) {
                onStateChanged(ConnectionState.CONNECTED, null)
                gatt.getService(Watch5Uuids.SERVICE_BATTERY)
                    ?.getCharacteristic(Watch5Uuids.CHAR_BATTERY_LEVEL)
                    ?.let { gatt.readCharacteristic(it) }
            }
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            Log.d("Watch5BLE", "onCharacteristicWrite ${characteristic.uuid} status=$status")
            isWriting = false
            drainWriteQueue()
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS && characteristic.uuid == Watch5Uuids.CHAR_BATTERY_LEVEL && value.isNotEmpty()) {
                onBatteryRead(value[0].toInt() and 0xFF)
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            val channel = if (characteristic.uuid == Watch5Uuids.CHAR_HEALTH_NOTIFY) "0x0AF2" else "0x0AF7"
            val entry = PacketLogEntry(System.currentTimeMillis(), PacketDirection.RX, channel, value)
            Log.d("Watch5BLE", "RX $channel: ${entry.hexString}")
            onPacketLogged(entry)
            onPacketReceived(characteristic.uuid, value)
        }
    }

    private fun enableNextNotification(gatt: BluetoothGatt): Boolean {
        val next = pendingNotifyQueue.poll() ?: return false
        gatt.setCharacteristicNotification(next, true)
        val cccd = next.getDescriptor(Watch5Uuids.CCCD) ?: return enableNextNotification(gatt)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
        } else {
            @Suppress("DEPRECATION")
            cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            @Suppress("DEPRECATION")
            gatt.writeDescriptor(cccd)
        }
        return true
    }
}
