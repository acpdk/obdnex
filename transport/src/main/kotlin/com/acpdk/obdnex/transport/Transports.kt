package com.acpdk.obdnex.transport

import android.Manifest.permission.ACCESS_LOCAL_NETWORK
import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.BLUETOOTH_SCAN
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass.Device.Major
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.Build
import androidx.core.content.edit
import com.acpdk.obdnex.core.ObdTransport

val OBD_NAME = Regex("obd|elm|link|scan|vgate|icar|veepeak|konnwei|carista|kiwi|panda|diag|viecar|bafx|foseal", RegexOption.IGNORE_CASE)

/** [kind] is how the adapter is reached: `usb`, `bluetooth`, `ble` or `wifi`. */
class Candidate(val name: String, val kind: String, val create: () -> ObdTransport)

@SuppressLint("MissingPermission")
class Transports(private val context: Context) {

    private val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
    private val preferences = context.getSharedPreferences("adapter", Context.MODE_PRIVATE)

    val permissions = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) addAll(listOf(BLUETOOTH_CONNECT, BLUETOOTH_SCAN))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) add(ACCESS_LOCAL_NETWORK)
    }.toTypedArray()

    fun candidates(): List<Candidate> {
        val last = preferences.getString(LAST, null)
        val bluetooth = adapter?.takeIf { it.isEnabled && canConnect() }
        return buildList {
            UsbTransport.drivers(context).forEach { add(Candidate(USB, "usb") { UsbTransport(context, it) }) }
            bluetooth?.let { addAll(paired(it, last)) }
            add(Candidate(WIFI, "wifi") { WifiTransport(context) })
            if (bluetooth != null && canScan()) {
                add(Candidate(BLE, "ble") { BleTransport(context, bluetooth) })
            }
        }.sortedByDescending { it.name == last }
    }

    fun protocol(name: String) = preferences.getString(PROTOCOL + name, null)?.firstOrNull()

    fun remember(name: String, protocol: Char?) =
        preferences.edit {
            putString(LAST, name)
            putString(PROTOCOL + name, protocol?.toString())
        }

    private fun paired(adapter: BluetoothAdapter, last: String?) = adapter.bondedDevices
        .filter { it.type != BluetoothDevice.DEVICE_TYPE_LE }
        .filter { it.bluetoothClass?.majorDeviceClass !in OTHER_DEVICES }
        .sortedByDescending { OBD_NAME.containsMatchIn(it.name.orEmpty()) }
        .map { device ->
            val name = device.name ?: device.address
            Candidate(name, "bluetooth") { BluetoothTransport(device, adapter, thorough = name == last || OBD_NAME.containsMatchIn(name)) }
        }

    private fun canConnect() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || granted(BLUETOOTH_CONNECT)

    private fun canScan() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && granted(BLUETOOTH_SCAN)

    private fun granted(permission: String) = context.checkSelfPermission(permission) == PERMISSION_GRANTED

    private companion object {
        const val LAST = "last"
        const val PROTOCOL = "protocol:"
        const val USB = "USB"
        const val WIFI = "Wi-Fi"
        const val BLE = "Bluetooth LE"
        val OTHER_DEVICES = setOf(Major.AUDIO_VIDEO, Major.COMPUTER, Major.HEALTH, Major.PERIPHERAL, Major.PHONE, Major.WEARABLE)
    }
}
