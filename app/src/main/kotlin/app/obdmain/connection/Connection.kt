package app.obdmain.connection

import app.obdmain.core.ObdTransport
import app.obdmain.core.Pid
import app.obdmain.core.Scanner
import app.obdmain.transport.Candidate
import app.obdmain.transport.Transports
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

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
        val scanner = scanner ?: return null
        return try {
            scanner.block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (this.scanner === scanner) drop(ConnectionState.Lost)
            null
        }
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
        transports.remember(candidate.name, scanner.protocol)
        return candidate.name
    }

    private fun drop(next: ConnectionState) {
        attempt?.cancel()
        pending?.close()
        pending = null
        transport?.close()
        transport = null
        scanner = null
        _state.value = next
    }
}
