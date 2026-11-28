package com.acpdk.obdnex.transport

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities.NET_CAPABILITY_NOT_VPN
import android.net.NetworkCapabilities.TRANSPORT_WIFI
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class WifiTransport(context: Context) : StreamTransport() {

    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private var socket: Socket? = null

    override val input: InputStream get() = socket?.getInputStream() ?: throw IOException(CLOSED)
    override val output: OutputStream get() = socket?.getOutputStream() ?: throw IOException(CLOSED)

    @Suppress("DEPRECATION")
    override suspend fun open() = withContext(Dispatchers.IO) {
        val wifi = connectivity.allNetworks
            .firstOrNull { network ->
                connectivity.getNetworkCapabilities(network)?.let { it.hasTransport(TRANSPORT_WIFI) && it.hasCapability(NET_CAPABILITY_NOT_VPN) } == true
            }
            ?: throw IOException("Wi-Fi is not connected")
        val properties = connectivity.getLinkProperties(wifi)
        val gateways = properties?.routes.orEmpty().mapNotNull { it.gateway?.hostAddress }.filter { it != ANY }
        val own = properties?.linkAddresses.orEmpty().mapNotNull { it.address.hostAddress }
        val nearby = HOSTS.filter { host -> own.any { it.substringBeforeLast('.') == host.substringBeforeLast('.') } }
        for (host in (gateways + nearby).distinct()) {
            for (port in PORTS) {
                val attempt = Socket()
                try {
                    wifi.bindSocket(attempt)
                    attempt.tcpNoDelay = true
                    attempt.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
                    socket = attempt
                    return@withContext
                } catch (_: Exception) {
                    attempt.close()
                }
            }
        }
        throw IOException("No Wi-Fi adapter answered")
    }

    override fun close() {
        runCatching { socket?.close() }
        socket = null
    }

    private companion object {
        const val CLOSED = "Wi-Fi adapter is not connected"
        const val ANY = "0.0.0.0"
        const val CONNECT_TIMEOUT_MS = 1500
        val HOSTS = listOf("192.168.0.10", "192.168.4.1", "192.168.1.10", "192.168.0.74")
        val PORTS = listOf(35000, 23)
    }
}
