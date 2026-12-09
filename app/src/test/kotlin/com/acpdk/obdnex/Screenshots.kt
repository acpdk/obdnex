package com.acpdk.obdnex

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.acpdk.obdnex.R
import com.acpdk.obdnex.core.BuiltIn
import com.acpdk.obdnex.core.Units
import com.acpdk.obdnex.ui.Display
import com.acpdk.obdnex.ui.SettingsScreen
import com.acpdk.obdnex.ui.Supporter
import com.acpdk.obdnex.ui.SupportersContent
import com.acpdk.obdnex.core.FuelType
import com.acpdk.obdnex.core.derived
import com.acpdk.obdnex.core.models
import com.acpdk.obdnex.data.Profile
import com.acpdk.obdnex.ui.ProfileEditScreen
import com.acpdk.obdnex.ui.SharedDataScreen
import com.acpdk.obdnex.ui.kit.ChooseSheet
import kotlinx.coroutines.runBlocking
import com.acpdk.obdnex.core.CodeKind
import com.acpdk.obdnex.core.EngineStatus
import com.acpdk.obdnex.core.FullScan
import com.acpdk.obdnex.core.Module
import com.acpdk.obdnex.core.ModuleRole
import com.acpdk.obdnex.core.Monitor
import com.acpdk.obdnex.core.MonitorStatus
import com.acpdk.obdnex.core.MonitorTest
import com.acpdk.obdnex.core.Progress
import com.acpdk.obdnex.core.QuickScan
import com.acpdk.obdnex.core.ScanStep
import com.acpdk.obdnex.core.Sensor
import com.acpdk.obdnex.core.TestKind
import com.acpdk.obdnex.core.TestTarget
import com.acpdk.obdnex.core.TroubleCode
import com.acpdk.obdnex.core.VehicleInfo
import com.acpdk.obdnex.core.pids
import com.acpdk.obdnex.core.Baseline
import com.acpdk.obdnex.core.Learner
import com.acpdk.obdnex.core.Reading
import com.acpdk.obdnex.live.LiveGrid
import com.acpdk.obdnex.live.ProfilePickSheet
import com.acpdk.obdnex.live.RecordingsScreen
import com.acpdk.obdnex.live.LiveState
import com.acpdk.obdnex.live.LiveView
import com.acpdk.obdnex.live.Sample
import com.acpdk.obdnex.live.SensorSheet
import com.acpdk.obdnex.live.TemplateSheet
import com.acpdk.obdnex.live.Track
import com.acpdk.obdnex.ui.AboutScreen
import com.acpdk.obdnex.ui.HomeScreen
import com.acpdk.obdnex.ui.Load
import com.acpdk.obdnex.ui.LocalNavigate
import com.acpdk.obdnex.ui.LocalToast
import com.acpdk.obdnex.ui.ReadScreen
import com.acpdk.obdnex.ui.Report
import com.acpdk.obdnex.ui.ScanTab
import com.acpdk.obdnex.ui.fullScanReport
import com.acpdk.obdnex.ui.kit.DkTheme
import com.acpdk.obdnex.ui.kit.PageScaffold
import com.acpdk.obdnex.ui.kit.ThemeMode
import com.acpdk.obdnex.ui.kit.rememberToastState
import com.acpdk.obdnex.ui.quickScanReport
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class Screenshots {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val sensors: List<Sensor> by lazy {
        val context = ApplicationProvider.getApplicationContext<ObdApplication>()
        pids(context.assets.open("sensors.json").bufferedReader().use { it.readText() }).flatMap { it.sensors }
    }

    private fun shot(name: String, mode: ThemeMode = ThemeMode.Light, screen: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent {
            val toast = rememberToastState()
            DkTheme(mode) {
                CompositionLocalProvider(LocalToast provides toast, LocalNavigate provides {}) { content() }
            }
        }
        compose.waitForIdle()
        if (screen) captureScreenRoboImage("$OUT/$name.png") else compose.onRoot().captureRoboImage("$OUT/$name.png")
    }

    @Test
    fun home() = shot("01-home") { HomeScreen {} }

    @Test
    fun about() = shot("11-about") { AboutScreen({}, {}) {} }

    @Test
    fun scanProgress() = shot("02-scan-progress") {
        ReadScreen(com.acpdk.obdnex.R.string.full_scan, Load.Loading, {}, progress = Progress(ScanStep.Modules, 0.47f)) { _: Unit -> }
    }

    @Test
    fun quickScanFaults() = shot("03-quick-scan-faults") {
        ReadScreen(com.acpdk.obdnex.R.string.quick_scan, Load.Ready(Report(quick, TITLES)), {}) { (scan, titles) ->
            quickScanReport(scan, titles, {}, ScanTab.Faults, {}, onClear = {})
        }
    }

    @Test
    fun fullScanModules() = shot("04-full-scan-modules") { Full(ScanTab.Modules) }

    @Test
    fun fullScanData() = shot("05-full-scan-data") { Full(ScanTab.Data) }

    @Test
    fun liveCards() = shot("06-live-cards") { Live(LiveView.Cards) }

    @Test
    fun liveCardsDark() = shot("07-live-cards-dark", ThemeMode.Dark) { Live(LiveView.Cards) }

    @Test
    fun liveCharts() = shot("08-live-charts") { Live(LiveView.Charts) }

    @Test
    fun liveWorkshop() = shot("12-live-workshop") { Live(LiveView.Cards, BuiltIn.Workshop) }

    @Test
    fun liveEconomy() = shot("13-live-economy-charts") { Live(LiveView.Charts, BuiltIn.Economy) }

    @Test
    fun profileEdit() {
        val app = ApplicationProvider.getApplicationContext<ObdApplication>()
        val id = runBlocking { app.history.save(Profile(name = "Family car", make = "Volkswagen", model = "Golf", year = 2017, engine = "1.6 TDI", vin = "WVWZZZAUZHW123456")) }
        shot("14-profile-edit") { ProfileEditScreen(id) {} }
    }

    @Test
    fun modelPicker() = shot("15-model-picker", screen = true) {
        val application = ApplicationProvider.getApplicationContext<ObdApplication>()
        ProfileEditScreen(null) {}
        ChooseSheet(stringResource(R.string.model), models(application.models, "Volkswagen").map { it to it }, "Golf", {}, {}, onCustom = {})
    }

    @Test
    fun sharedData() = shot("16-shared-data") { SharedDataScreen {} }

    @Test
    fun liveUsUnits() {
        Display.units = Units.forCountry("US")
        shot("17-live-cards-us-units") { Live(LiveView.Cards) }
        Display.units = Units()
    }

    @Test
    @Config(qualifiers = "+es")
    fun settingsSpanish() = shot("18-settings-es") { SettingsScreen({}, {}) {} }

    @Test
    @Config(qualifiers = "+ar")
    fun quickScanArabic() = shot("19-quick-scan-ar") {
        ReadScreen(R.string.quick_scan, Load.Ready(Report(quick, TITLES)), {}) { (scan, titles) ->
            quickScanReport(scan, titles, {}, ScanTab.Faults, {}, onClear = {})
        }
    }

    @Test
    fun supporters() = shot("20-supporters") {
        SupportersContent(
            listOf(
                Supporter("Marta G.", 3), Supporter("Taller Hermanos Ruiz", 3), Supporter("Jonas", 2), Supporter("Priya S.", 2),
                Supporter("Luca", 1), Supporter("Ana Torres", 1), Supporter("Kenji", 1), Supporter("Olivier", 1),
            ),
            onBack = {},
            sponsors = "https://github.com/sponsors/example",
        )
    }

    @Test
    fun sensorPicker() = shot("09-sensor-picker", screen = true) {
        Live(LiveView.Cards)
        val state = remember { liveState() }
        SensorSheet(sensors, state.selected, {}) {}
    }

    @Test
    fun templates() = shot("10-templates", screen = true) {
        Live(LiveView.Cards)
        val state = remember { liveState() }
        TemplateSheet(listOf(BuiltIn.Mixture.template.copy(name = "Weekend track day")), sensors, state.selected, { true }, {}, {}) {}
    }

    @Composable
    private fun Full(tab: ScanTab) = ReadScreen(com.acpdk.obdnex.R.string.full_scan, Load.Ready(Report(fullScan, TITLES)), {}) { (scan, titles) ->
        fullScanReport(scan, titles, {}, tab, {}, onClear = {})
    }

    @Composable
    private fun Live(view: LiveView, template: BuiltIn = BuiltIn.Standard, learned: Boolean = false) {
        val state = remember { liveState(template).let { if (learned) it.copy(learned = learned(it)) else it } }
        PageScaffold(stringResource(com.acpdk.obdnex.R.string.live_data), {}) {
            LiveGrid(state, view, {}, null, {}, {}, onMove = { _, _ -> }, onRecord = {}.takeIf { learned })
        }
    }

    /** What a few drives taught: the same waves, with a charge a little higher than today's so the battery reads low. */
    private fun learned(state: LiveState): Map<String, Baseline> {
        val learner = Learner()
        (0 until SAMPLES * 4).forEach { index ->
            val seconds = index / RATE
            val readings = state.selected.map { sensor ->
                Reading(sensor, if (sensor.id == "VPWR") 14.6f + 0.1f * sin(seconds).toFloat() else wave(sensor.id, seconds) * 0.97f)
            }
            learner.add(readings, 2000f)
        }
        return learner.drain().mapValues { it.value.copy(sessions = 3) }
    }

    @Test
    fun liveLearned() = shot("21-live-learned") { Live(LiveView.Cards, learned = true) }

    @Test
    fun recordings() = shot("22-recordings") { RecordingsScreen({}) {} }

    @Test
    fun pickProfile() = shot("23-pick-profile", screen = true) { ProfilePickSheet({}) {} }

    private fun liveState(template: BuiltIn = BuiltIn.Standard): LiveState {
        val derived = derived(sensors.mapTo(mutableSetOf()) { it.id }, FuelType.Petrol, 1.6f)
        val selected = template.template.pick(sensors + derived.keys.map { it.sensor })
        val tracks = selected.associateWith { sensor ->
            val samples = (0 until SAMPLES).map { index ->
                val seconds = index / RATE
                Sample(seconds, wave(sensor.id, seconds))
            }
            Track(samples, samples.minOf { it.value }, samples.maxOf { it.value })
        }
        return LiveState(available = pids(json()), selected = selected, large = setOf("RPM", "C_ECONOMY"), tracks = tracks, derived = derived, profile = 1L)
    }

    private fun json() = ApplicationProvider.getApplicationContext<ObdApplication>().assets.open("sensors.json").bufferedReader().use { it.readText() }

    private fun wave(id: String, t: Double): Float {
        val s = sin(t / 9 * PI).toFloat()
        return when (id) {
            "RPM" -> 2100f + 900f * s
            "VSS" -> 72f + 18f * s
            "ECT" -> 91f + 2f * s
            "LOAD_PCT" -> 38f + 14f * s
            "SHRTFT1" -> 2.3f + 3f * sin(t * 1.7).toFloat()
            "LONGFT1" -> 6.3f
            "MAF" -> 14f + 6f * s
            "IAT" -> 31f + s
            "TP" -> 18f + 9f * s
            "VPWR" -> 14.1f + 0.1f * s
            "C_ECONOMY" -> 6.4f + 1.5f * s
            "C_FUEL" -> 4.6f + 1.2f * s
            "C_TRIM1" -> 8.6f + 3f * sin(t * 1.7).toFloat()
            "C_TRIM2" -> -2.1f + 2f * s
            "C_VE" -> 84f + 6f * s
            "C_BOOST" -> 45f + 30f * s
            "C_IAT_RISE" -> 12f + 4f * s
            "C_GEARING" -> 34.2f
            "C_AFR" -> 14.7f + 0.3f * s
            "SPARKADV" -> 18f + 6f * s
            else -> s
        }
    }

    private val quick = QuickScan(STATUS, listOf(TroubleCode("P0301", CodeKind.Stored), TroubleCode("P0171", CodeKind.Pending)), 12.4f)

    private val fullScan = FullScan(
        STATUS,
        listOf(
            TroubleCode("P0301", CodeKind.Stored, Module("7E8", ModuleRole.Engine)),
            TroubleCode("U0121", CodeKind.Stored, Module("7E9", ModuleRole.Transmission)),
        ),
        listOf(
            MonitorTest(TestTarget(TestKind.Catalyst, 1), 0x01, 0.42f, 0f, 0.65f, ""),
            MonitorTest(TestTarget(TestKind.OxygenSensor, 1, 1), 0x02, 0.78f, 0.55f, 1.1f, "V"),
            MonitorTest(TestTarget(TestKind.MisfireCylinder, 1), 0x0C, 38f, 0f, 20f, ""),
        ),
        12.4f,
        VehicleInfo(
            vin = "WVWZZZ1KZBW123456",
            calibration = "03C906056DG",
            calibrationCheck = "8F1A22C3",
            controlModule = "ECM-EngineControl",
            fuel = null,
            protocol = "ISO 15765-4 (CAN 11/500)",
            adapter = "ELM327 v1.5",
            modules = listOf(Module("7E8", ModuleRole.Engine), Module("7E9", ModuleRole.Transmission), Module("7EA", ModuleRole.Other)),
        ),
    )

    private companion object {
        const val OUT = "build/outputs/roborazzi"
        const val SAMPLES = 600
        const val RATE = 10.0
        val TITLES = mapOf(
            "P0301" to "Cylinder 1 misfire detected",
            "P0171" to "System too lean (bank 1)",
            "U0121" to "Lost communication with ABS control module",
        )
        val STATUS = EngineStatus(
            engineLight = true,
            codeCount = 2,
            diesel = false,
            monitors = listOf(
                MonitorStatus(Monitor.Misfire, true), MonitorStatus(Monitor.FuelSystem, true), MonitorStatus(Monitor.Components, true),
                MonitorStatus(Monitor.Catalyst, false), MonitorStatus(Monitor.EvaporativeSystem, false), MonitorStatus(Monitor.OxygenSensor, true),
                MonitorStatus(Monitor.OxygenSensorHeater, true), MonitorStatus(Monitor.EgrVvt, true),
            ),
        )
    }
}
