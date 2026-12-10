package com.acpdk.obdnex

import android.app.Application
import androidx.core.content.edit
import androidx.work.Configuration
import com.acpdk.obdnex.connection.Connection
import com.acpdk.obdnex.connection.ConnectionState
import com.acpdk.obdnex.core.Command
import com.acpdk.obdnex.core.closest
import com.acpdk.obdnex.core.models
import com.acpdk.obdnex.core.FaultCatalog
import com.acpdk.obdnex.core.VinDecoder
import com.acpdk.obdnex.core.VehicleGroup
import com.acpdk.obdnex.core.liveReport
import com.acpdk.obdnex.core.traceReport
import com.acpdk.obdnex.core.typeReport
import com.acpdk.obdnex.core.makeLines
import com.acpdk.obdnex.core.manufacturerCommands
import com.acpdk.obdnex.core.moduleHeaders
import com.acpdk.obdnex.core.pids
import com.acpdk.obdnex.core.scanReport
import com.acpdk.obdnex.core.testReport
import com.acpdk.obdnex.data.Analysis
import com.acpdk.obdnex.data.History
import com.acpdk.obdnex.data.Profile
import com.acpdk.obdnex.live.ConnectionService
import com.acpdk.obdnex.live.LiveSession
import com.acpdk.obdnex.live.Recorder
import com.acpdk.obdnex.sharing.Sharing
import com.acpdk.obdnex.transport.Transports
import java.time.Year
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class Identity(val make: String, val model: String?, val year: Int?)

class ObdApplication : Application(), Configuration.Provider {
    override val workManagerConfiguration: Configuration get() = Configuration.Builder().build()

    val scope = MainScope()
    val catalog by lazy { pids(asset("sensors.json")) }
    val connection by lazy { Connection(Transports(this), catalog, scope) }
    val history by lazy { History(this) }
    val recorder by lazy { Recorder(this, history, scope) }
    val sharing by lazy { Sharing(this, history, scope) }
    val live by lazy { LiveSession(connection, getSharedPreferences("live", MODE_PRIVATE), history, scope, ::share, ::manufacturer, recorder) }
    val settings by lazy { AppSettings(this) }
    val vins by lazy { VinDecoder(asset("vin.json"), asset("vin_types.tsv"), asset("vin_patterns.tsv")) }
    val models by lazy { asset("models.txt").lines().filter(String::isNotBlank) }
    val faults = FaultCatalog { assets.open("faults.jsonl") }
    private val vehicleLoading = Mutex()
    private var vehicles: VehicleData? = null

    override fun onCreate() {
        super.onCreate()
        scope.launch(Dispatchers.IO) { cacheDir.resolve(EXPORTS).deleteRecursively() }
        scope.launch { runCatching { history.prune() } }
        scope.launch(Dispatchers.IO) {
            sharing.load()
            sharing.schedule()
        }
        scope.launch {
            connection.state.collect { state ->
                if (ConnectionService.needed(state, false)) ConnectionService.start(this@ObdApplication)
                if (state !is ConnectionState.Connected) return@collect
                sharing.healthy = null
                sharing.fuel = null
                runCatching {
                    val vin = connection.read { vin() }
                    history.connected(vin)
                    identify(vin)
                }
                launch { runCatching { vehicleData() } }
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
        if (analysis is Analysis.Live && sharing.traces.value) sharing.offer(traceReport(vehicle, analysis.recording)?.describedBy(connection.adapter, connection.protocol))
        sharing.offer(
            when (analysis) {
                is Analysis.Quick -> scanReport(vehicle, analysis.scan.codes, status = analysis.scan.status)
                is Analysis.Full -> scanReport(vehicle, analysis.scan.codes, status = analysis.scan.status)
                is Analysis.Live -> analysis.recording.takeIf { sharing.healthy == true }?.let { liveReport(vehicle, it) }
                is Analysis.Drive -> testReport(vehicle, analysis.result)
                is Analysis.Freeze -> null
            }?.describedBy(connection.adapter, connection.protocol),
        )
    }

    private suspend fun identify(vin: String?) {
        val (make, model, year) = identity(vin) ?: return
        history.identify(vin ?: return, make, model, year)
    }

    suspend fun identity(vin: String?): Identity? = withContext(Dispatchers.IO) {
        val decoded = vins.decode(vin, Year.now().value) ?: return@withContext null
        val learned = sharing.knowledge.value?.type(decoded.text)
        val make = decoded.make ?: learned?.make ?: return@withContext null
        val taught = learned?.takeIf { it.make.equals(make, ignoreCase = true) }
        Identity(
            make,
            closest(models(models, make), decoded.model) ?: taught?.model ?: decoded.model,
            decoded.year ?: taught?.first?.takeIf { it == taught.last },
        )
    }

    /** Makes a profile for the connected car, named and filled in from its VIN where the app can read it, and makes it active. */
    suspend fun profileForCar(fallback: String): Long {
        val vin = history.vin
        val known = vin?.let { history.profileWithVin(it) }
        if (known != null) {
            history.activate(known.id)
            return known.id
        }
        val identity = identity(vin)
        val name = listOfNotNull(identity?.make, identity?.model).joinToString(" ").ifBlank { fallback }
        val id = history.save(Profile(name = name, make = identity?.make.orEmpty(), model = identity?.model.orEmpty(), year = identity?.year, vin = vin))
        history.activate(id)
        return id
    }

    suspend fun learnType(profile: Profile) {
        val vin = profile.vin ?: return
        if (profile.make.isBlank() || profile.model.isBlank()) return
        val known = identity(vin)
        if (known != null && known.make.equals(profile.make, ignoreCase = true) && known.model.equals(profile.model, ignoreCase = true)) return
        val key = "type:${vin.take(TYPE_KEY)}:${profile.make}:${profile.model}"
        if (sharing.answered(key)) return
        if (sharing.offer(typeReport(VehicleGroup(profile.make, profile.model, profile.year, null, null), vin))) sharing.answer(key)
    }

    suspend fun knownModules(): List<String> = vehicleData()?.modules.orEmpty()

    suspend fun manufacturer(): List<Command> = vehicleData()?.commands.orEmpty()

    /**
     * What the bundled vehicle data says about the active profile's car. The 20 MB file is read once per make, model
     * and year, and already when the car connects, so live data and the full scan do not wait for it.
     */
    private suspend fun vehicleData(): VehicleData? = withContext(Dispatchers.IO) {
        val profile = history.active.value?.let { history.profile(it) } ?: return@withContext null
        val car = Triple(profile.make, profile.model, profile.year)
        vehicleLoading.withLock {
            vehicles?.takeIf { it.car == car } ?: run {
                val make = profile.make.ifBlank { null }
                val lines = assets.open(VEHICLES).bufferedReader().useLines { makeLines(it, make) }
                val commands = runCatching { manufacturerCommands(lines.asSequence(), make, profile.model.ifBlank { null }, profile.year) }.getOrDefault(emptyList())
                VehicleData(car, commands, moduleHeaders(lines.asSequence(), make))
            }.also { vehicles = it }
        }
    }

    suspend fun forget() {
        history.deleteAll()
        sharing.forget()
        PREFERENCES.forEach { getSharedPreferences(it, MODE_PRIVATE).edit { clear() } }
    }

    private fun asset(name: String) = assets.open(name).bufferedReader().use { it.readText() }
}

private class VehicleData(val car: Triple<String, String, Int?>, val commands: List<Command>, val modules: List<String>)

private const val EXPORTS = "reports"
private const val VEHICLES = "vehicles.jsonl"
private const val TYPE_KEY = 8
private val PREFERENCES = listOf("adapter", "live")
