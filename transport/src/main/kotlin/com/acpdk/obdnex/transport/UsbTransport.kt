package com.acpdk.obdnex.transport

import android.os.Build.VERSION_CODES.TIRAMISU
import android.os.Build.VERSION.SDK_INT
import android.hardware.usb.UsbDevice
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import androidx.core.content.ContextCompat
import com.acpdk.obdnex.core.ObdTransport
import com.hoho.android.usbserial.driver.UsbSerialDriver
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class UsbTransport(private val context: Context, private val driver: UsbSerialDriver) : ObdTransport {

    private val manager = context.getSystemService(UsbManager::class.java)
    private val buffer = ByteArray(512)
    private var port: UsbSerialPort? = null

    override suspend fun open() {
        if (!manager.hasPermission(driver.device) && !allowed()) throw IOException("USB access was not allowed")
        withContext(Dispatchers.IO) {
            val opened = driver.ports.firstOrNull() ?: throw IOException("USB adapter has no port")
            val connection = manager.openDevice(driver.device) ?: throw IOException("USB adapter did not open")
            runCatching { opened.open(connection) }.onFailure { connection.close() }.getOrThrow()
            port = opened
            for (speed in SPEEDS) {
                val answered = runCatching {
                    opened.setParameters(speed, UsbSerialPort.DATABITS_8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
                    exchange("ATI", PROBE_MS)
                }
                if (answered.isSuccess) return@withContext
            }
            throw IOException("USB adapter did not respond")
        }
    }

    override suspend fun send(command: String) = withContext(Dispatchers.IO) { exchange(command, RESPONSE_TIMEOUT.inWholeMilliseconds) }

    override fun close() {
        runCatching { port?.close() }
        port = null
    }

    private fun exchange(command: String, patience: Long): String {
        val port = port ?: throw IOException("USB adapter is not connected")
        port.write("$command\r".toByteArray(), WRITE_MS)
        val response = StringBuilder()
        val deadline = System.currentTimeMillis() + patience
        while ('>' !in response) {
            if (System.currentTimeMillis() > deadline) throw IOException("USB adapter did not respond")
            response.append(String(buffer, 0, port.read(buffer, READ_MS), Charsets.ISO_8859_1))
        }
        return response.substring(0, response.indexOf('>')).replace("\u0000", "")
    }

    private suspend fun allowed(): Boolean {
        val answer = CompletableDeferred<Boolean>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val device = if (SDK_INT >= TIRAMISU) intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java) else null
                if (device == null || device == driver.device) answer.complete(intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false))
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(PERMISSION), ContextCompat.RECEIVER_NOT_EXPORTED)
        try {
            val intent = Intent(PERMISSION).setPackage(context.packageName)
            manager.requestPermission(driver.device, PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_MUTABLE))
            return withTimeoutOrNull(PERMISSION_MS) { answer.await() } ?: false
        } finally {
            context.unregisterReceiver(receiver)
        }
    }

    companion object {
        private const val PERMISSION = "com.acpdk.obdnex.USB_PERMISSION"
        private const val PERMISSION_MS = 30_000L
        private const val PROBE_MS = 1500L
        private const val WRITE_MS = 1000
        private const val READ_MS = 200
        private val SPEEDS = listOf(38400, 115200, 9600)

        fun drivers(context: Context): List<UsbSerialDriver> =
            UsbSerialProber.getDefaultProber().findAllDrivers(context.getSystemService(UsbManager::class.java))
    }
}
