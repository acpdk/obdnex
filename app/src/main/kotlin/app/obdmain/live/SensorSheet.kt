package app.obdmain.live

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.obdmain.R
import app.obdmain.core.Sensor
import app.obdmain.ui.kit.DkIcons
import app.obdmain.ui.kit.DkSpace
import app.obdmain.ui.kit.Group
import app.obdmain.ui.kit.IconBtn
import app.obdmain.ui.kit.Panel
import app.obdmain.ui.kit.RowItem
import app.obdmain.ui.kit.Sheet
import app.obdmain.ui.kit.SheetHead

@Composable
fun SensorSheet(sensors: List<Sensor>, selected: List<Sensor>, onSelect: (List<Sensor>) -> Unit, onDismiss: () -> Unit) = Sheet(onDismiss, scrolls = false) {
    SheetHead(stringResource(R.string.choose_sensors), stringResource(R.string.choose_sensors_hint))
    LazyColumn(
        contentPadding = PaddingValues(DkSpace.s4),
        verticalArrangement = Arrangement.spacedBy(DkSpace.s2),
    ) {
        item {
            Group(stringResource(R.string.shown_sensors)) {
                selected.forEachIndexed { index, sensor ->
                    row {
                        RowItem(
                            sensor.name,
                            trailing = {
                                Row(horizontalArrangement = Arrangement.spacedBy(DkSpace.s1)) {
                                    IconBtn(DkIcons.Up, stringResource(R.string.move_up), { onSelect(selected.moved(index)) }, small = true, enabled = index > 0)
                                    IconBtn(DkIcons.X, stringResource(R.string.remove), { onSelect(selected - sensor) }, small = true)
                                }
                            },
                        )
                    }
                }
            }
        }
        item { Group(stringResource(R.string.available_sensors)) {} }
        items(sensors.filter { it !in selected }, key = { it.id }) { sensor ->
            Panel {
                RowItem(sensor.name, trailing = { IconBtn(DkIcons.Plus, stringResource(R.string.add), { onSelect(selected + sensor) }, small = true) })
            }
        }
    }
}

private fun List<Sensor>.moved(index: Int) = toMutableList().apply { add(index - 1, removeAt(index)) }
