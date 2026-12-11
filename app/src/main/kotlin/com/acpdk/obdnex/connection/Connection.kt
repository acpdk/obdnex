package com.acpdk.obdnex.connection

import com.acpdk.obdnex.core.ObdTransport
import com.acpdk.obdnex.core.Pid
import com.acpdk.obdnex.core.Scanner
import com.acpdk.obdnex.core.Adapter
import com.acpdk.obdnex.transport.BleTransport
import com.acpdk.obdnex.transport.Candidate
import com.acpdk.obdnex.transport.Transports
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val ATTEMPTS = 2

sealed interface ConnectionState {
    data object Idle : ConnectionState
    data object Connecting : ConnectionState
    data class Connected(val adapter: String) : ConnectionState
    data object NotFound : ConnectionState
    data object Lost : ConnectionState
}

class Connection(private val transports: Transports, private val catalog: List<Pid>, private val scope: CoroutineScope) {

    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Idle)
    val state = _state.asStateFlow()
    val permissions get() = transports.permissions

    private var transport: ObdTransport? = null
    private var pending: ObdTransport? = null
    private var scanner: Scanner? = null
    private var attempt: Job? = null
    private var current: Candidate? = null

    /** The adapter in use, as anonymous reports describe it. Never its Bluetooth or Wi-Fi name. */
    var adapter: Adapter? = null
        private set
    var protocol: Char? = null
        private set
    private val recovering = Mutex()

    fun connect() {
        disconnect()
        _state.value = ConnectionState.Connecting
        attempt = scope.launch {
            val candidates = runCatching { transports.candidates() }.getOrDefault(emptyList())
            val adapter = candidates.firstNotNullOfOrNull { attach(it) }
            _state.value = adapter?.let(ConnectionState::Connected) ?: ConnectionState.NotFound
        }
    }

    fun disconnect() = drop(ConnectionState.Idle)

    suspend fun <T> read(block: suspend Scanner.() -> T): T? {
        repeat(ATTEMPTS) { attempt ->
            val scanner = scanner ?: return null
            try {
                return scanner.block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (attempt == ATTEMPTS - 1 || !recover(scanner)) {
                    if (this.scanner === scanner) drop(ConnectionState.Lost)
                    return null
                }
            }
        }
        return null
    }

    private suspend fun recover(failed: Scanner): Boolean = recovering.withLock {
        if (scanner !== failed) return scanner != null
        val candidate = current ?: return false
        transport?.close()
        transport = null
        scanner = null
        _state.value = ConnectionState.Connecting
        val name = attach(candidate)
        _state.value = name?.let(ConnectionState::Connected) ?: ConnectionState.Lost
        name != null
    }

    private suspend fun attach(candidate: Candidate): String? {
        val transport = candidate.create().also { pending = it }
        val scanner = Scanner(transport, catalog)
        var connected = false
        try {
            transport.open()
            connected = scanner.connect(transports.protocol(candidate.name))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            connected = false
        } finally {
            if (pending === transport) pending = null
            if (!connected) transport.close()
        }
        if (!connected) return null
        this.transport = transport
        this.scanner = scanner
        current = candidate
        adapter = Adapter(candidate.kind, scanner.chip)
        protocol = scanner.protocol
        transports.remember(candidate.name, scanner.protocol)
        return (transport as? BleTransport)?.device?.let { "${candidate.name} · $it" } ?: candidate.name
    }

    private fun drop(next: ConnectionState) {
        attempt?.cancel()
        pending?.close()
        pending = null
        current = null
        adapter = null
        protocol = null
        transport?.close()
        transport = null
        scanner = null
        _state.value = next
    }
}
