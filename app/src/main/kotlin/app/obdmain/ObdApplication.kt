package app.obdmain

import android.app.Application
import androidx.core.content.edit
import app.obdmain.connection.Connection
import app.obdmain.connection.ConnectionState
import app.obdmain.core.Command
import app.obdmain.core.closest
import app.obdmain.core.models
import app.obdmain.core.FaultCatalog
import app.obdmain.core.VinDecoder
import app.obdmain.core.liveReport
import app.obdmain.core.manufacturerCommands
import app.obdmain.core.pids
import app.obdmain.core.scanReport
import app.obdmain.core.testReport
import app.obdmain.data.Analysis
import app.obdmain.data.History
import app.obdmain.sharing.Sharing
import app.obdmain.transport.Transports
import java.time.Year
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ObdApplication : Application() {
    val scope = MainScope()
    val catalog by lazy { pids(asset("sensors.json")) }
    val connection by lazy { Connection(Transports(this), catalog, scope) }
    val history by lazy { History(this) }
    val sharing by lazy { Sharing(this, history, scope) }
    val settings by lazy { AppSettings(this) }
    val vins by lazy { VinDecoder(asset("vin.json"), asset("vin_types.tsv"), asset("vin_patterns.tsv")) }
    val models by lazy { asset("models.txt").lines().filter(String::isNotBlank) }
    val faults = FaultCatalog { assets.open("faults.jsonl") }

    override fun onCreate() {
        super.onCreate()
        scope.launch(Dispatchers.IO) { cacheDir.resolve(EXPORTS).deleteRecursively() }
        scope.launch(Dispatchers.IO) {
            sharing.load()
            sharing.schedule()
        }
        scope.launch {
            connection.state.collect { state ->
                if (state !is ConnectionState.Connected) return@collect
                sharing.healthy = null
                sharing.fuel = null
                runCatching {
                    val vin = connection.read { vin() }
                    history.connected(vin)
                    identify(vin)
                }
            }
        }
    }

    suspend fun record(analysis: Analysis): Long {
        val id = history.record(analysis)
        share(analysis)
        return id
    }

    suspend fun share(analysis: Analysis) {
        when (analysis) {
            is Analysis.Quick -> {
                sharing.healthy = analysis.scan.codes.isEmpty()
                sharing.lastCodes = analysis.scan.codes.map { it.code }.distinct()
                sharing.scanned()
            }
            is Analysis.Full -> {
                sharing.healthy = analysis.scan.codes.isEmpty()
                sharing.lastCodes = analysis.scan.codes.map { it.code }.distinct()
                sharing.fuel = analysis.scan.info.fuel
                sharing.scanned()
            }
            else -> Unit
        }
        val vehicle = sharing.vehicle()
        sharing.offer(
            when (analysis) {
                is Analysis.Quick -> scanReport(vehicle, analysis.scan.codes, status = analysis.scan.status)
                is Analysis.Full -> scanReport(vehicle, analysis.scan.codes, status = analysis.scan.status)
                is Analysis.Live -> analysis.recording.takeIf { sharing.healthy == true }?.let { liveReport(vehicle, it) }
                is Analysis.Drive -> testReport(vehicle, analysis.result)
                is Analysis.Freeze -> null
            },
        )
    }

    private suspend fun identify(vin: String?) {
        val decoded = withContext(Dispatchers.IO) { vins.decode(vin, Year.now().value) } ?: return
        val make = decoded.make ?: return
        history.identify(decoded.text, make, closest(models(models, make), decoded.model), decoded.year)
    }

    suspend fun manufacturer(): List<Command> = withContext(Dispatchers.IO) {
        val profile = history.active.value?.let { history.profile(it) } ?: return@withContext emptyList()
        assets.open(VEHICLES).bufferedReader().useLines { manufacturerCommands(it, profile.make.ifBlank { null }, profile.model.ifBlank { null }, profile.year) }
    }

    suspend fun forget() {
        history.deleteAll()
        sharing.forget()
        PREFERENCES.forEach { getSharedPreferences(it, MODE_PRIVATE).edit { clear() } }
    }

    private fun asset(name: String) = assets.open(name).bufferedReader().use { it.readText() }
}

private const val EXPORTS = "reports"
private const val VEHICLES = "vehicles.jsonl"
private val PREFERENCES = listOf("adapter", "live")
