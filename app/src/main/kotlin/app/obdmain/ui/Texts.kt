package app.obdmain.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.obdmain.R
import app.obdmain.core.BATTERY
import app.obdmain.core.Sensor
import app.obdmain.live.number
import app.obdmain.ui.kit.DkSpace
import app.obdmain.ui.kit.DkTheme
import app.obdmain.ui.kit.Kpi

@Composable
fun Sensor.label() = if (id == BATTERY) stringResource(R.string.battery) else name

@Composable
fun MonoText(text: String) = Text(text, style = DkTheme.type.mono, color = DkTheme.colors.text)

@Composable
fun VoltsText(volts: Float) = Text(stringResource(R.string.volts, volts), style = DkTheme.type.mono, color = DkTheme.colors.text)

@Composable
fun MutedText(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = DkTheme.colors.textMuted)

@Composable
fun SensorKpi(sensor: Sensor, value: Float?, comparison: String?, label: String = sensor.name) = Column(Modifier.padding(DkSpace.s4)) {
    Kpi(label, value?.let { sensor.number(it) } ?: stringResource(R.string.no_value), unit = sensor.shownUnit, comparison = comparison)
}
