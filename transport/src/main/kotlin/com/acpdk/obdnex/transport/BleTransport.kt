package com.acpdk.obdnex.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattCharacteristic.PROPERTY_NOTIFY
import android.bluetooth.BluetoothGattCharacteristic.PROPERTY_WRITE
import android.bluetooth.BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import com.acpdk.obdnex.core.ObdTransport
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

@SuppressLint("MissingPermission")
@Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
class BleTransport(private val context: Context, private val adapter: BluetoothAdapter) : ObdTransport {

    private val incoming = Channel<Char>(Channel.UNLIMITED)
    private val ready = CompletableDeferred<BluetoothGattCharacteristic>()
    private var gatt: BluetoothGatt? = null
    private var writer: BluetoothGattCharacteristic? = null

    /** The adapter the scan picked, by name or address, so the user can tell it from one in another car. */
    var device: String? = null
        private set

    private val callback = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS || newState != BluetoothProfile.STATE_CONNECTED || !gatt.discoverServices()) fail()
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) return fail()
            val serial = gatt.services
                .filter { it.uuid.toString().take(PREFIX) !in GENERIC_SERVICES }
                .sortedByDescending { it.uuid.toString().take(PREFIX) in SERIAL_SERVICES }
                .firstNotNullOfOrNull { service ->
                    val notify = service.characteristics.firstOrNull { it.properties and PROPERTY_NOTIFY != 0 }
                    val write = service.characteristics.firstOrNull {
                        it.properties and (PROPERTY_WRITE or PROPERTY_WRITE_NO_RESPONSE) != 0
                    }
                    val descriptor = notify?.getDescriptor(CLIENT_CONFIG)
                    if (write != null && descriptor != null) Triple(notify, write, descriptor) else null
                } ?: return fail()
            val (notify, write, descriptor) = serial
            if (write.properties and PROPERTY_WRITE_NO_RESPONSE != 0) {
                write.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            }
            writer = write
            gatt.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
            gatt.setCharacteristicNotification(notify, true)
            descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            gatt.writeDescriptor(descriptor)
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) return fail()
            writer?.let(ready::complete)
        }

        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) =
            receive(characteristic.value)

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) = receive(value)
    }

    override suspend fun open() {
        val device = scan() ?: throw IOException("No BLE adapter found")
        this.device = device.name ?: device.address
        gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        withTimeoutOrNull(RESPONSE_TIMEOUT) { ready.await() } ?: throw IOException("BLE adapter did not respond")
    }

    override suspend fun send(command: String): String {
        val gatt = gatt ?: throw IOException("BLE adapter is not connected")
        val writer = ready.await()
        while (incoming.tryReceive().isSuccess) {}
        return withTimeoutOrNull(RESPONSE_TIMEOUT) {
            writer.value = "$command\r".toByteArray()
            if (!gatt.writeCharacteristic(writer)) throw IOException("BLE adapter refused the command")
            buildString {
                while (true) {
                    val char = incoming.receive()
                    if (char == '>') break
                    append(char)
                }
            }
        } ?: throw IOException("BLE adapter did not respond")
    }

    override fun close() {
        runCatching {
            gatt?.disconnect()
            gatt?.close()
        }
        gatt = null
        fail()
    }

    private fun receive(bytes: ByteArray?) {
        bytes?.forEach { if (it.toInt() != 0) incoming.trySend(it.toInt().toChar()) }
    }

    private fun fail() {
        val error = IOException("BLE adapter disconnected")
        ready.completeExceptionally(error)
        incoming.close(error)
    }

    private suspend fun scan(): BluetoothDevice? {
        val scanner = adapter.bluetoothLeScanner ?: throw IOException("Bluetooth is off")
        val found = ConcurrentHashMap<BluetoothDevice, Int>()
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val serial = result.scanRecord?.serviceUuids.orEmpty().any { it.uuid.toString().take(PREFIX) in SERIAL_SERVICES }
                if (serial || OBD_NAME.containsMatchIn(result.device.name.orEmpty())) found[result.device] = result.rssi
            }
        }
        scanner.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), callback)
        try {
            withTimeoutOrNull(SCAN_TIMEOUT) {
                while (found.isEmpty()) delay(SCAN_STEP)
                delay(SCAN_SETTLE)
            }
        } finally {
            scanner.stopScan(callback)
        }
        return found.maxByOrNull { it.value }?.key
    }

    private companion object {
        val SCAN_TIMEOUT = 6.seconds
        val SCAN_STEP = 200.milliseconds
        val SCAN_SETTLE = 1.seconds
        const val PREFIX = 8
        val SERIAL_SERVICES = setOf("0000fff0", "0000ffe0", "000018f0", "e7810a71", "49535343", "6e400001")
        val GENERIC_SERVICES = setOf("00001800", "00001801", "0000180a")
        val CLIENT_CONFIG: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
