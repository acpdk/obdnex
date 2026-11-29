package com.acpdk.obdnex.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.res.stringResource
import com.acpdk.obdnex.R
import com.acpdk.obdnex.core.FaultInfo
import com.acpdk.obdnex.core.Likelihood
import com.acpdk.obdnex.ui.kit.Badge
import com.acpdk.obdnex.ui.kit.Banner
import com.acpdk.obdnex.ui.kit.DkSpace
import com.acpdk.obdnex.ui.kit.DkTheme
import com.acpdk.obdnex.ui.kit.Group
import com.acpdk.obdnex.ui.kit.RowItem
import com.acpdk.obdnex.ui.kit.SettingRow
import com.acpdk.obdnex.ui.kit.Tone
import com.acpdk.obdnex.ui.kit.valueRow

@Composable
fun FaultScreen(code: String, onBack: () -> Unit, onCode: (String) -> Unit) {
    val faults = app().faults
    val state by produceState<Load<FaultInfo>>(Load.Loading, code) {
        value = faults.find(code)?.let { Load.Ready(it) } ?: Load.Failed
    }
    ReadScreen(R.string.trouble_code, state, onBack, failedTitle = R.string.code_not_in_catalog, failedText = R.string.code_not_in_catalog_hint) { fault ->
        item {
            Column(verticalArrangement = Arrangement.spacedBy(DkSpace.s2)) {
                Text(fault.code, style = DkTheme.type.mono, color = DkTheme.colors.accent)
                Text(fault.title, style = MaterialTheme.typography.headlineMedium, color = DkTheme.colors.text)
                if (fault.description.isNotEmpty()) Text(fault.description, style = MaterialTheme.typography.bodyMedium, color = DkTheme.colors.text)
            }
        }
        val flags = listOfNotNull(
            (R.string.flag_engine_light to Tone.Danger).takeIf { fault.flags.engineLight },
            (R.string.flag_emissions to Tone.Warn).takeIf { fault.flags.emissions },
            (R.string.flag_drive_cycle to Tone.Plain).takeIf { fault.flags.driveCycle },
            (R.string.flag_limp_mode to Tone.Danger).takeIf { fault.flags.limpMode },
        )
        if (flags.isNotEmpty()) {
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(DkSpace.s2), verticalArrangement = Arrangement.spacedBy(DkSpace.s2)) {
                    flags.forEach { (text, tone) -> Badge(stringResource(text), tone = tone) }
                }
            }
        }
        knownFixes(fault.code)
        if (fault.causes.isNotEmpty()) {
            item {
                Group(stringResource(R.string.causes)) {
                    fault.causes.forEach { cause ->
                        row { SettingRow(cause.label) { Badge(stringResource(cause.likelihood.label), tone = cause.likelihood.tone) } }
                    }
                }
            }
        }
        if (fault.symptoms.isNotEmpty()) {
            item { Group(stringResource(R.string.symptoms)) { fault.symptoms.forEach { row { SettingRow(it) } } } }
        }
        fault.repair?.let { repair ->
            item {
                val cost = stringResource(R.string.cost)
                val time = stringResource(R.string.time)
                Group(stringResource(R.string.repair)) {
                    row { SettingRow(stringResource(R.string.difficulty)) { Badge(stringResource(repair.difficulty.label), tone = Tone.Plain) } }
                    row { SettingRow(stringResource(R.string.do_it_yourself)) { MutedText(stringResource(if (repair.diy) R.string.yes else R.string.no)) } }
                    valueRow(cost, repair.cost)
                    valueRow(time, repair.hours)
                }
            }
        }
        if (fault.related.isNotEmpty()) {
            item {
                Group(stringResource(R.string.related_codes)) {
                    fault.related.forEach { related -> row { RowItem(related, mono = true, onClick = { onCode(related) }) } }
                }
            }
        }
        item { Banner(stringResource(R.string.mechanic_disclaimer)) }
    }
}

val Likelihood.tone
    get() = when (this) {
        Likelihood.High -> Tone.Danger
        Likelihood.Medium -> Tone.Warn
        Likelihood.Low -> Tone.Plain
    }
