package app.obdmain

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import app.obdmain.R
import app.obdmain.core.BuiltIn
import app.obdmain.core.Units
import app.obdmain.ui.Display
import app.obdmain.ui.SettingsScreen
import app.obdmain.ui.Supporter
import app.obdmain.ui.SupportersContent
import app.obdmain.core.FuelType
import app.obdmain.core.derived
import app.obdmain.core.models
import app.obdmain.data.Profile
import app.obdmain.ui.ProfileEditScreen
import app.obdmain.ui.SharedDataScreen
import app.obdmain.ui.kit.ChooseSheet
import kotlinx.coroutines.runBlocking
import app.obdmain.core.CodeKind
import app.obdmain.core.EngineStatus
import app.obdmain.core.FullScan
import app.obdmain.core.Module
import app.obdmain.core.ModuleRole
import app.obdmain.core.Monitor
import app.obdmain.core.MonitorStatus
import app.obdmain.core.MonitorTest
import app.obdmain.core.Progress
import app.obdmain.core.QuickScan
import app.obdmain.core.ScanStep
import app.obdmain.core.Sensor
import app.obdmain.core.TestKind
import app.obdmain.core.TestTarget
import app.obdmain.core.TroubleCode
import app.obdmain.core.VehicleInfo
import app.obdmain.core.pids
import app.obdmain.live.LiveGrid
import app.obdmain.live.LiveState
import app.obdmain.live.LiveView
import app.obdmain.live.Sample
import app.obdmain.live.SensorSheet
import app.obdmain.live.TemplateSheet
import app.obdmain.live.Track
import app.obdmain.ui.AboutScreen
import app.obdmain.ui.HomeScreen
import app.obdmain.ui.Load
import app.obdmain.ui.LocalNavigate
import app.obdmain.ui.LocalToast
import app.obdmain.ui.ReadScreen
import app.obdmain.ui.Report
import app.obdmain.ui.ScanTab
import app.obdmain.ui.fullScanReport
import app.obdmain.ui.kit.DkTheme
import app.obdmain.ui.kit.PageScaffold
import app.obdmain.ui.kit.ThemeMode
import app.obdmain.ui.kit.rememberToastState
import app.obdmain.ui.quickScanReport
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
        ReadScreen(app.obdmain.R.string.full_scan, Load.Loading, {}, progress = Progress(ScanStep.Modules, 0.47f)) { _: Unit -> }
    }

    @Test
    fun quickScanFaults() = shot("03-quick-scan-faults") {
        ReadScreen(app.obdmain.R.string.quick_scan, Load.Ready(Report(quick, TITLES)), {}) { (scan, titles) ->
            quickScanReport(scan, titles, {}, ScanTab.Faults, {}, onClear = {})
        }
    }

    @Test
    fun clearConfirmKeepsItsButton() {
        val context = ApplicationProvider.getApplicationContext<ObdApplication>()
        val clear = context.getString(R.string.clear_codes)
        val understood = context.getString(R.string.clear_codes_understood)
        val buttons = hasText(clear) and hasClickAction()
        shot("21-full-scan-faults", screen = true) { Full(ScanTab.Faults) }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(clear))
        compose.onNode(buttons).performClick()
        compose.waitForIdle()
        captureScreenRoboImage("$OUT/22-clear-confirm.png")
        compose.onNodeWithText(understood).performClick()
        compose.waitForIdle()
        captureScreenRoboImage("$OUT/23-clear-confirm-checked.png")
        compose.onAllNodes(buttons).assertCountEquals(2)
        compose.onAllNodes(buttons)[1].assertIsDisplayed().assertIsEnabled()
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
        ) {}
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
    private fun Full(tab: ScanTab) = ReadScreen(app.obdmain.R.string.full_scan, Load.Ready(Report(fullScan, TITLES)), {}) { (scan, titles) ->
        fullScanReport(scan, titles, {}, tab, {}, onClear = {})
    }

    @Composable
    private fun Live(view: LiveView, template: BuiltIn = BuiltIn.Standard) {
        val state = remember { liveState(template) }
        PageScaffold(stringResource(app.obdmain.R.string.live_data), {}) {
            LiveGrid(state, view, {}, null, {}, {}) { _, _ -> }
        }
    }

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
        return LiveState(available = pids(json()), selected = selected, large = setOf("RPM", "C_ECONOMY"), tracks = tracks, derived = derived)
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
