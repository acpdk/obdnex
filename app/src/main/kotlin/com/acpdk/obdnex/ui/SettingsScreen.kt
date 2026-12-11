package com.acpdk.obdnex.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.acpdk.obdnex.BuildConfig
import com.acpdk.obdnex.R
import com.acpdk.obdnex.core.Distance
import com.acpdk.obdnex.core.Economy
import com.acpdk.obdnex.core.Pressure
import com.acpdk.obdnex.core.Temperature
import com.acpdk.obdnex.ui.kit.ConfirmSheet
import com.acpdk.obdnex.ui.kit.Group
import com.acpdk.obdnex.ui.kit.Page
import com.acpdk.obdnex.ui.kit.ThemeMode
import com.acpdk.obdnex.ui.kit.actionRow
import com.acpdk.obdnex.ui.kit.linkRow
import com.acpdk.obdnex.ui.kit.segRow
import com.acpdk.obdnex.ui.kit.switchRow
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(onBack: () -> Unit, onShared: () -> Unit, onAbout: () -> Unit) {
    val app = app()
    val history = app.history
    val toast = LocalToast.current
    val resources = LocalResources.current
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    val theme by app.settings.theme.collectAsStateWithLifecycle()
    val sharing by app.sharing.enabled.collectAsStateWithLifecycle()
    val traces by app.sharing.traces.collectAsStateWithLifecycle()
    var restoring by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    fun tell(message: Int, error: Boolean = false) = toast.show(resources.getString(message), error)
    val backup = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = history.backup()
                    withContext(Dispatchers.IO) { resolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) } }
                }.fold({ tell(R.string.backup_saved) }, { tell(R.string.backup_failed, error = true) })
            }
        }
    }
    val restore = rememberLauncherForActivityResult(OpenDocument()) { uri -> restoring = uri?.toString() }
    Page(stringResource(R.string.settings), onBack) {
        item {
            val label = stringResource(R.string.theme)
            Group(stringResource(R.string.appearance)) {
                segRow(
                    label,
                    listOf(
                        ThemeMode.Light to resources.getString(R.string.theme_light),
                        ThemeMode.System to resources.getString(R.string.theme_system),
                        ThemeMode.Dark to resources.getString(R.string.theme_dark),
                    ),
                    theme,
                    app.settings::theme,
                )
            }
        }
        item {
            val context = LocalContext.current
            val awake by app.settings.awake.collectAsStateWithLifecycle()
            val power = remember { context.getSystemService<PowerManager>() }
            val free = power?.isIgnoringBatteryOptimizations(context.packageName) == true
            val keepScreenOn = stringResource(R.string.keep_screen_on)
            val keepScreenOnHint = stringResource(R.string.keep_screen_on_hint)
            val batteryUse = stringResource(R.string.battery_use)
            val batteryUseHint = stringResource(R.string.battery_use_hint)
            Group(stringResource(R.string.in_the_car), hint = stringResource(R.string.in_the_car_hint)) {
                switchRow(keepScreenOn, awake, app.settings::awake, keepScreenOnHint)
                if (!free) {
                    linkRow(batteryUse, small = batteryUseHint) {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()))
                        }
                    }
                }
            }
        }
        item {
            val units by app.settings.units.collectAsStateWithLifecycle()
            val unitsLabel = stringResource(R.string.units)
            Group(unitsLabel) {
                segRow(resources.getString(R.string.temperature), listOf(Temperature.Celsius to "°C", Temperature.Fahrenheit to "°F"), units.temperature) {
                    app.settings.units(units.copy(temperature = it))
                }
                segRow(resources.getString(R.string.distance), listOf(Distance.Kilometres to "km", Distance.Miles to "mi"), units.distance) {
                    app.settings.units(units.copy(distance = it))
                }
                segRow(resources.getString(R.string.pressure), listOf(Pressure.Kilopascals to "kPa", Pressure.Bar to "bar", Pressure.Psi to "psi"), units.pressure) {
                    app.settings.units(units.copy(pressure = it))
                }
                segRow(
                    resources.getString(R.string.fuel_economy),
                    listOf(
                        Economy.LitresPer100 to "L/100",
                        Economy.KilometresPerLitre to "km/L",
                        Economy.MpgUs to resources.getString(R.string.mpg_us),
                        Economy.MpgUk to resources.getString(R.string.mpg_uk),
                    ),
                    units.economy,
                ) { app.settings.units(units.copy(economy = it)) }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            item {
                val context = LocalContext.current
                Group(stringResource(R.string.language)) {
                    linkRow(resources.getString(R.string.app_language), value = Locale.getDefault().displayLanguage.replaceFirstChar { it.titlecase() }) {
                        context.startActivity(Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                    }
                }
            }
        }
        if (app.sharing.available) {
            item {
                val share = stringResource(R.string.share_anonymous)
                val shareHint = stringResource(R.string.share_anonymous_hint)
                val shared = stringResource(R.string.shared_data)
                val traceLabel = stringResource(R.string.share_traces)
                val traceHint = stringResource(R.string.share_traces_hint)
                Group(stringResource(R.string.improve), hint = stringResource(R.string.improve_hint)) {
                    switchRow(share, sharing, app.sharing::enable, shareHint)
                    if (sharing) switchRow(traceLabel, traces, app.sharing::shareTraces, traceHint)
                    linkRow(shared, onClick = onShared)
                }
            }
        }
        item {
            Group(stringResource(R.string.your_data), hint = stringResource(R.string.your_data_hint)) {
                actionRow(resources.getString(R.string.back_up)) { backup.launch(BACKUP_NAME) }
                actionRow(resources.getString(R.string.restore)) { restore.launch(arrayOf("application/json")) }
                actionRow(resources.getString(R.string.delete_all), danger = true) { deleting = true }
            }
        }
        item {
            val about = stringResource(R.string.about_app)
            Group(stringResource(R.string.about)) {
                linkRow(about, value = BuildConfig.VERSION_NAME, onClick = onAbout)
            }
        }
    }
    restoring?.let { uri ->
        ConfirmSheet(
            stringResource(R.string.restore_title),
            stringResource(R.string.restore_warning),
            stringResource(R.string.restore),
            {
                scope.launch {
                    runCatching {
                        val json = withContext(Dispatchers.IO) { resolver.openInputStream(uri.toUri())!!.use { it.readAtMost(MAX_BACKUP).decodeToString() } }
                        history.restore(json)
                    }.fold({ tell(R.string.restore_done) }, { tell(R.string.restore_failed, error = true) })
                }
            },
            { restoring = null },
            danger = true,
        )
    }
    if (deleting) {
        ConfirmSheet(
            stringResource(R.string.delete_all_title),
            stringResource(R.string.delete_all_warning),
            stringResource(R.string.delete_forever),
            {
                scope.launch {
                    app.forget()
                    tell(R.string.delete_all_done)
                }
            },
            { deleting = false },
            danger = true,
        )
    }
}

private const val BACKUP_NAME = "obdnex-backup.json"

/** Larger than any backup the app writes: the database keeps only shortened recordings. */
private const val MAX_BACKUP = 32 * 1024 * 1024

/** Reads the whole stream, but refuses one larger than [limit] bytes instead of running out of memory. */
private fun InputStream.readAtMost(limit: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val count = read(buffer)
        if (count < 0) return out.toByteArray()
        if (out.size() + count > limit) throw IOException("Backup is larger than $limit bytes")
        out.write(buffer, 0, count)
    }
}
