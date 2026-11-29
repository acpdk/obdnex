package com.acpdk.obdnex.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@SuppressLint("MissingPermission")
class BluetoothTransport(
    private val device: BluetoothDevice,
    private val adapter: BluetoothAdapter,
    private val thorough: Boolean,
) : StreamTransport() {

    private var socket: BluetoothSocket? = null

    override val input: InputStream get() = socket?.inputStream ?: throw IOException(CLOSED)
    override val output: OutputStream get() = socket?.outputStream ?: throw IOException(CLOSED)

    override suspend fun open() = withContext(Dispatchers.IO) {
        adapter.cancelDiscovery()
        val ways = listOf<() -> BluetoothSocket>(
            { device.createRfcommSocketToServiceRecord(SERIAL_PORT) },
            { device.createInsecureRfcommSocketToServiceRecord(SERIAL_PORT) },
            { device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType).invoke(device, FIRST_CHANNEL) as BluetoothSocket },
        )
        var failure: Exception? = null
        for (create in if (thorough) ways else ways.take(1)) {
            try {
                socket = create()
                socket?.connect()
                return@withContext
            } catch (error: Exception) {
                failure = error
                close()
            }
        }
        throw IOException(failure)
    }

    override fun close() {
        runCatching { socket?.close() }
        socket = null
    }

    private companion object {
        const val CLOSED = "Bluetooth adapter is not connected"
        const val FIRST_CHANNEL = 1
        val SERIAL_PORT: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }
}
