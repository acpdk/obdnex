package com.acpdk.obdnex.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.acpdk.obdnex.R
import com.acpdk.obdnex.ui.kit.Banner
import com.acpdk.obdnex.ui.kit.Cell
import com.acpdk.obdnex.ui.kit.DkSpace
import com.acpdk.obdnex.ui.kit.DkTheme
import com.acpdk.obdnex.ui.kit.GridGroup
import com.acpdk.obdnex.ui.kit.Group
import com.acpdk.obdnex.ui.kit.SettingRow
import com.acpdk.obdnex.ui.kit.Tone
import com.acpdk.obdnex.ui.kit.valueRow
import java.time.Year

@Composable
fun VehicleInfoScreen(onBack: () -> Unit) {
    val vins = app().vins
    ReadScreen(R.string.vehicle_info, readViewModel { vehicleInfo() }, onBack) { info ->
        val vin = vins.decode(info.vin, Year.now().value)
        if (vin?.misread == true) item { Banner(stringResource(R.string.vin_misread), tone = Tone.Warn) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(DkSpace.s2)) {
                Group(stringResource(R.string.vehicle)) {
                    info.vin?.let { row { SettingRow(stringResource(R.string.vin)) { MonoText(it) } } }
                    (vin?.make ?: vin?.maker)?.let { row { SettingRow(stringResource(R.string.make), small = it) } }
                    vin?.model?.let { row { SettingRow(stringResource(R.string.model), small = it) } }
                }
                val facts = listOfNotNull(
                    vin?.country?.let { stringResource(R.string.country) to it },
                    vin?.year?.let { stringResource(R.string.model_year) to it.toString() },
                    info.fuel?.let { stringResource(R.string.fuel) to stringResource(it.label) },
                )
                GridGroup(null, facts) { (label, value), modifier ->
                    Cell(label, modifier) { Text(value, style = MaterialTheme.typography.bodyMedium, color = DkTheme.colors.text) }
                }
            }
        }
        item {
            Group(stringResource(R.string.control_modules)) {
                info.controlModule?.let { row { SettingRow(stringResource(R.string.control_module_name), small = it) } }
                info.calibration?.let { row { SettingRow(stringResource(R.string.calibration)) { MonoText(it) } } }
                info.calibrationCheck?.let { row { SettingRow(stringResource(R.string.calibration_check)) { MonoText(it) } } }
                info.modules.forEach { module -> row { SettingRow(stringResource(module.role.label, module.id)) } }
            }
        }
        item {
            val protocol = stringResource(R.string.protocol)
            val adapter = stringResource(R.string.adapter)
            Group(stringResource(R.string.connection)) {
                valueRow(protocol, info.protocol)
                valueRow(adapter, info.adapter, mono = true)
            }
        }
    }
}
